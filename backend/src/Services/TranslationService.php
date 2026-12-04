<?php

declare(strict_types=1);

namespace App\Services;

class TranslationService {
    private const MYMEMORY_EMAIL = 'petcare_app_dev@gmail.com';

    /**
     * Translates English pet care response into natural, grammatically correct Tamil.
     * Preserves markdown formatting (headers, bold labels, bullet points, numbered sections)
     * using bounded parallel requests for low latency.
     */
    public function englishToTamil(string $englishText): string {
        $text = trim($englishText);
        if (empty($text)) {
            return '';
        }

        $paragraphs = preg_split("/(\r\n|\n|\r){2,}/u", $text);
        $lineJobs = [];
        $parsedStructure = [];

        foreach ($paragraphs as $pIdx => $para) {
            $trimmed = trim($para);
            if (empty($trimmed)) continue;

            $lines = explode("\n", $trimmed);
            $paraItems = [];

            foreach ($lines as $line) {
                $trimLine = trim($line);
                if (empty($trimLine)) continue;

                // Preserve markdown list prefixes (-, *, 1., •) while translating body text
                if (preg_match('/^(\s*[-*•]\s+|\s*\d+\.\s+)(.*)$/u', $trimLine, $m)) {
                    $prefix = $m[1];
                    $content = trim($m[2]);
                } else {
                    $prefix = '';
                    $content = $trimLine;
                }

                if ($content === '') {
                    continue;
                }

                $segments = $this->splitLongSegment($content, 360);
                $segKeys = [];
                foreach ($segments as $seg) {
                    $cacheKey = md5($seg);
                    if (!isset($lineJobs[$cacheKey])) {
                        $lineJobs[$cacheKey] = $seg;
                    }
                    $segKeys[] = $cacheKey;
                }

                $paraItems[] = [
                    'prefix' => $prefix,
                    'keys' => $segKeys
                ];
            }

            if (!empty($paraItems)) {
                $parsedStructure[] = $paraItems;
            }
        }

        // Translate all unique segments in parallel batches
        $translatedMap = $this->translateBatch($lineJobs, 'en', 'ta');

        $translatedParagraphs = [];
        foreach ($parsedStructure as $paraItems) {
            $transLines = [];
            foreach ($paraItems as $item) {
                $parts = [];
                foreach ($item['keys'] as $key) {
                    $parts[] = $translatedMap[$key] ?? ($lineJobs[$key] ?? '');
                }
                $transLines[] = $item['prefix'] . trim(implode(' ', $parts));
            }
            $translatedParagraphs[] = implode("\n", $transLines);
        }

        $fullTamil = implode("\n\n", $translatedParagraphs);
        $fullTamil = $this->refineTamilPetTerms($fullTamil);

        return OllamaService::deduplicateResponse($fullTamil);
    }

    /**
     * Splits overly long paragraphs into <= maxLen segments at sentence boundaries.
     */
    private function splitLongSegment(string $text, int $maxLen = 360): array {
        if (mb_strlen($text) <= $maxLen) {
            return [$text];
        }

        $sentences = preg_split('/(?<=[.!?।॥])\s+/u', $text);
        if (count($sentences) <= 1) {
            return [$text];
        }

        $batches = [];
        $current = '';
        foreach ($sentences as $s) {
            $s = trim($s);
            if ($s === '') continue;
            if ($current === '') {
                $current = $s;
            } elseif (mb_strlen($current . ' ' . $s) <= $maxLen) {
                $current .= ' ' . $s;
            } else {
                $batches[] = $current;
                $current = $s;
            }
        }
        if ($current !== '') {
            $batches[] = $current;
        }
        return $batches;
    }

    /**
     * Executes translations concurrently via curl_multi (capped concurrency) with Lingva fallback.
     *
     * @param array<string,string> $items Map of key => source text
     * @return array<string,string> Map of key => translated text
     */
    private function translateBatch(array $items, string $from, string $to): array {
        if (empty($items)) {
            return [];
        }

        if (count($items) === 1) {
            $k = array_key_first($items);
            return [$k => $this->translateSingleQuery($items[$k], $from, $to)];
        }

        $results = [];
        $chunks = array_chunk($items, 6, true);

        foreach ($chunks as $chunk) {
            $mh = curl_multi_init();
            $handles = [];

            foreach ($chunk as $key => $text) {
                $url = 'https://api.mymemory.translated.net/get?q=' . urlencode($text) . '&langpair=' . urlencode("{$from}|{$to}") . '&de=' . urlencode(self::MYMEMORY_EMAIL);
                $ch = curl_init($url);
                curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
                curl_setopt($ch, CURLOPT_CONNECTTIMEOUT, 2);
                curl_setopt($ch, CURLOPT_TIMEOUT, 4);
                curl_setopt($ch, CURLOPT_SSL_VERIFYPEER, false);
                curl_setopt($ch, CURLOPT_USERAGENT, 'PetCareAssistant/2.0');
                curl_multi_add_handle($mh, $ch);
                $handles[$key] = $ch;
            }

            $running = null;
            do {
                $status = curl_multi_exec($mh, $running);
                if ($running) {
                    curl_multi_select($mh, 0.2);
                }
            } while ($running > 0 && $status === CURLM_OK);

            $needsFallback = [];
            foreach ($handles as $key => $ch) {
                $raw = curl_multi_getcontent($ch);
                $code = curl_getinfo($ch, CURLINFO_HTTP_CODE);
                curl_multi_remove_handle($mh, $ch);
                curl_close($ch);

                $translated = null;
                if ($code === 200 && !empty($raw)) {
                    $json = json_decode($raw, true);
                    $candidate = trim((string)($json['responseData']['translatedText'] ?? ''));
                    if (
                        !empty($candidate) &&
                        stripos($candidate, 'MYMEMORY WARNING') === false &&
                        stripos($candidate, 'QUERY LENGTH LIMIT') === false
                    ) {
                        $translated = $candidate;
                    }
                }

                if ($translated !== null) {
                    $results[$key] = $translated;
                } else {
                    $needsFallback[$key] = $chunk[$key];
                }
            }
            curl_multi_close($mh);

            foreach ($needsFallback as $key => $text) {
                $results[$key] = $this->translateLingvaOrKeep($text, $from, $to);
            }
        }

        return $results;
    }

    private function translateLingvaOrKeep(string $text, string $from, string $to): string {
        $lingvaUrl = 'https://lingva.ml/api/v1/' . urlencode($from) . '/' . urlencode($to) . '/' . urlencode($text);
        $ch2 = curl_init($lingvaUrl);
        curl_setopt($ch2, CURLOPT_RETURNTRANSFER, true);
        curl_setopt($ch2, CURLOPT_CONNECTTIMEOUT, 2);
        curl_setopt($ch2, CURLOPT_TIMEOUT, 3);
        curl_setopt($ch2, CURLOPT_SSL_VERIFYPEER, false);
        $raw2 = curl_exec($ch2);
        $code2 = curl_getinfo($ch2, CURLINFO_HTTP_CODE);
        curl_close($ch2);

        if ($code2 === 200 && !empty($raw2)) {
            $json2 = json_decode($raw2, true);
            if (!empty($json2['translation'])) {
                return trim((string)$json2['translation']);
            }
        }

        return $text;
    }

    /**
     * Translates Tamil script to English for query understanding.
     */
    public function tamilToEnglish(string $tamilText): string {
        $text = trim($tamilText);
        if (empty($text)) return '';
        return $this->translateText($text, 'ta', 'en');
    }

    /**
     * Counts Tanglish words in a string so chat language detection and normalization share one lexicon.
     */
    public function countTanglishMarkers(string $text): int {
        $pattern = '/\b(naai|naaiku|naaikku|poonai|poonaiku|poonaikku|muyal|muyalukku|saapadu|sapadu|saapdala|saapidala|sapidala|saapudala|saapda|saapida|thanni|kudikala|kudikkala|kudukkalaam|kudukkalam|kudukalama|kudukkava|marundhu|marunthu|thaduppoosi|thaduppusi|udambu|udampu|enna|pannanum|seiyanum|seiyalam|panradhu|pannuthu|pannalam|varudhu|irukku|iruku|valikudhu|valikuthu|vaanthi|vanthi|kakkitu|kaaichal|kaichal|beethi|kalichal|sollunga|sollu|epdi|eppadi|romba|rombha|konjam|aagudhu|aguthu|poganuma|poga|kadi|pasikala|thookkam|kutti|kuttikku|mattum|kaal|kaadhu|kannu|vayiru|kitta)\b/iu';
        if (preg_match_all($pattern, $text, $matches)) {
            return count($matches[0]);
        }
        return 0;
    }

    /**
     * Translates an associative array of short UI/card fields in a single parallel curl_multi pass.
     *
     * @param array<string,string> $fields
     * @return array<string,string>
     */
    public function translateFields(array $fields, string $from = 'en', string $to = 'ta'): array {
        $jobs = [];
        foreach ($fields as $k => $v) {
            $trimmed = trim((string)$v);
            if ($trimmed !== '') {
                $jobs[$k] = $trimmed;
            }
        }
        if (empty($jobs)) {
            return $fields;
        }

        $translated = $this->translateBatch($jobs, $from, $to);
        $out = $fields;
        foreach ($translated as $k => $val) {
            $out[$k] = $to === 'ta' ? $this->refineTamilPetTerms($val) : $val;
        }
        return $out;
    }

    /**
     * Normalizes Tanglish (Tamil written in English alphabet) to English for model understanding.
     */
    public function normalizeTanglish(string $text): string {
        $clean = trim($text);

        $tanglishMap = [
            '/\b(saapdala|saapidala|sapidala|saapudala|saapda matikuthu|saapida maatenguthu|saapida mudiyala)\b/iu' => 'not eating',
            '/\b(thanni kudikala|thanni kudikkala|water kudikala)\b/iu' => 'not drinking water',
            '/\b(udambu sari illa|udambu mudiyala|udampu mudiyala)\b/iu' => 'not feeling well / sick',
            '/\b(fever irukku|fever iruku|kaaichal irukku|kaichal irukku|kaaichal|kaichal)\b/iu' => 'has a fever',
            '/\b(vomit panrathu|vomit pannuthu|kakkitu iruku|vomit varudhu|vaanthi edukkudhu|vaanthi varudhu|vaanthi|vanthi)\b/iu' => 'is vomiting',
            '/\b(loose motion|loose stools|vethanai|beethi|kalichal)\b/iu' => 'has diarrhea',
            '/\b(enna pannanum|enna seiyanum|enna panna|enna seiyalaam)\b/iu' => 'what should I do',
            '/\b(enna saapaadu|enna sapadu|enna food)\b/iu' => 'what food',
            '/\b(kudukkalaam|kudukkalam|kudukalama|kudukkava)\b/iu' => 'can I give',
            '/\b(marundhu|marunthu)\b/iu' => 'medicine',
            '/\b(thaduppoosi|thaduppusi)\b/iu' => 'vaccination',
            '/\b(naai|naaiku|naaikku|kutti|kuttikku)\b/iu' => 'dog',
            '/\b(poonai|poonaiku|poonaikku)\b/iu' => 'cat',
            '/\b(muyal|muyalukku)\b/iu' => 'rabbit',
            '/\b(vali|valikudhu|valikuthu)\b/iu' => 'pain / hurting',
            '/\b(kuraikkudhu|kuraikuthu|sound vidudhu)\b/iu' => 'barking',
            '/\b(doctor kitta poga|vet kitta poga|doctor kitta poganuma)\b/iu' => 'visit the veterinarian',
            '/\b(uyirukku aabatha|abathaa)\b/iu' => 'is it dangerous or life-threatening',
            '/\b(sollunga|sollu)\b/iu' => 'please explain',
            '/\b(epdi|eppadi)\b/iu' => 'how',
            '/\b(pasikala)\b/iu' => 'loss of appetite'
        ];

        $normalized = $clean;
        foreach ($tanglishMap as $pattern => $replacement) {
            $normalized = preg_replace($pattern, $replacement, $normalized);
        }

        return $normalized;
    }

    /**
     * Translates a single sentence / statement using MyMemory API with email quota.
     */
    private function translateText(string $text, string $from, string $to): string {
        $trimmed = trim($text);
        if (empty($trimmed)) return '';

        // If very long, split by sentence to avoid quota cuts
        if (mb_strlen($trimmed) > 300) {
            $sentences = preg_split('/(?<=[.!?।॥])\s+/u', $trimmed);
            if (count($sentences) > 1) {
                $parts = [];
                foreach ($sentences as $s) {
                    $ts = trim($s);
                    if (!empty($ts)) {
                        $parts[] = $this->translateSingleQuery($ts, $from, $to);
                    }
                }
                return implode(' ', $parts);
            }
        }

        return $this->translateSingleQuery($trimmed, $from, $to);
    }

    private function translateSingleQuery(string $text, string $from, string $to): string {
        $url = 'https://api.mymemory.translated.net/get?q=' . urlencode($text) . '&langpair=' . urlencode("{$from}|{$to}") . '&de=' . urlencode(self::MYMEMORY_EMAIL);

        $ch = curl_init($url);
        curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
        curl_setopt($ch, CURLOPT_TIMEOUT, 6);
        curl_setopt($ch, CURLOPT_SSL_VERIFYPEER, false);
        curl_setopt($ch, CURLOPT_USERAGENT, 'PetCareAssistant/2.0');

        $raw = curl_exec($ch);
        $code = curl_getinfo($ch, CURLINFO_HTTP_CODE);
        curl_close($ch);

        if ($code === 200 && !empty($raw)) {
            $json = json_decode($raw, true);
            if (!empty($json['responseData']['translatedText'])) {
                $candidate = trim((string)$json['responseData']['translatedText']);
                if (!empty($candidate) && stripos($candidate, 'MYMEMORY WARNING') === false && stripos($candidate, 'QUERY LENGTH LIMIT') === false) {
                    return $candidate;
                }
            }
        }

        // Secondary fallback: Lingva Translate mirror
        $lingvaUrl = 'https://lingva.ml/api/v1/' . urlencode($from) . '/' . urlencode($to) . '/' . urlencode($text);
        $ch2 = curl_init($lingvaUrl);
        curl_setopt($ch2, CURLOPT_RETURNTRANSFER, true);
        curl_setopt($ch2, CURLOPT_TIMEOUT, 5);
        curl_setopt($ch2, CURLOPT_SSL_VERIFYPEER, false);
        $raw2 = curl_exec($ch2);
        $code2 = curl_getinfo($ch2, CURLINFO_HTTP_CODE);
        curl_close($ch2);

        if ($code2 === 200 && !empty($raw2)) {
            $json2 = json_decode($raw2, true);
            if (!empty($json2['translation'])) {
                return trim((string)$json2['translation']);
            }
        }

        return $text;
    }

    /**
     * Refines key veterinary terms to natural Tamil while keeping essential clinical terms in parentheses when helpful.
     */
    private function refineTamilPetTerms(string $text): string {
        $replacements = [
            '/(?<!\()\bvaccination\b(?!\))/i' => 'தடுப்பூசி',
            '/(?<!\()\bvaccines\b(?!\))/i' => 'தடுப்பூசிகள்',
            '/(?<!\()\bveterinarian\b(?!\))/i' => 'கால்நடை மருத்துவர்',
            '/(?<!\()\bvet\b(?!\))/i' => 'கால்நடை மருத்துவர்',
            '/(?<!\()\bGI stasis\b(?!\))/i' => 'செரிமானப் பாதை முடக்கம் (GI stasis)',
            '/(?<!\()\btimothy hay\b(?!\))/i' => 'திமோதி புல் (Timothy hay)',
            '/(?<!\()\bkibble\b(?!\))/i' => 'உலர் உணவு (Kibble)',
            '/(?<!\()\bparvovirus\b(?!\))/i' => 'பார்வோவைரஸ் (Parvovirus)',
            '/(?<!\()\bdehydration\b(?!\))/i' => 'நீர்ச்சத்து குறைபாடு (Dehydration)',
            '/(?<!\()\bdermatitis\b(?!\))/i' => 'தோல் அழற்சி (Dermatitis)'
        ];

        $cleaned = $text;
        foreach ($replacements as $pattern => $rep) {
            $cleaned = preg_replace($pattern, $rep, $cleaned);
        }

        // Strip any stray markdown asterisks left over from translation
        $cleaned = str_replace('**', '', $cleaned);
        // Strip any CJK Chinese or foreign non-Latin and non-Tamil glyphs
        $cleaned = preg_replace('/[\x{4e00}-\x{9fff}]+/u', '', $cleaned);
        $cleaned = preg_replace('/[\x{0B00}-\x{0B7F}]+/u', '', $cleaned); // Odia
        $cleaned = preg_replace('/[ ]{2,}/u', ' ', $cleaned);

        return $cleaned;
    }
}
