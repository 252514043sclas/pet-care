<?php

declare(strict_types=1);

namespace App\Services;

class OllamaService {
    private string $baseUrl;
    private string $model;
    private int $numThreads;
    private int $numGpu;

    public function __construct(
        string $baseUrl = 'http://127.0.0.1:11434',
        string $model = 'qwen3-vl:2b',
        int $numThreads = 6, // 6 physical cores of i5-11400F for peak memory bandwidth
        int $numGpu = 0 // Enforce CPU mode to protect 2GB GT 1030
    ) {
        $this->baseUrl = rtrim(getenv('OLLAMA_BASE_URL') ?: $baseUrl, '/');
        $this->model = getenv('OLLAMA_MODEL') ?: $model;
        $this->numThreads = (int)(getenv('OLLAMA_NUM_THREADS') ?: $numThreads);
        $this->numGpu = (int)(getenv('OLLAMA_NUM_GPU') ?: $numGpu);
    }

    public function getBaseUrl(): string {
        return $this->baseUrl;
    }

    public function getModel(): string {
        return $this->model;
    }

    /**
     * Check if Ollama is running and model is available
     */
    public function getHealth(): array {
        $ch = curl_init("{$this->baseUrl}/api/tags");
        curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
        curl_setopt($ch, CURLOPT_TIMEOUT, 4);
        $res = curl_exec($ch);
        $httpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
        curl_close($ch);

        if ($httpCode !== 200 || empty($res)) {
            return [
                'status' => 'offline',
                'message' => 'Ollama service is not reachable at ' . $this->baseUrl,
                'model_loaded' => false,
                'model' => $this->model
            ];
        }

        $data = json_decode($res, true);
        $models = $data['models'] ?? [];
        $modelFound = false;

        foreach ($models as $m) {
            $name = $m['name'] ?? '';
            if ($name === $this->model || str_starts_with($name, $this->model)) {
                $modelFound = true;
                break;
            }
        }

        return [
            'status' => 'online',
            'message' => 'Ollama is operational',
            'model_loaded' => $modelFound,
            'model' => $this->model,
            'available_models' => array_column($models, 'name')
        ];
    }

    /**
     * Build default CPU-tuned inference options.
     */
    private function defaultOptions(array $extraOptions = [], int $defaultNumPredict = 1200): array {
        return array_merge([
            'num_gpu' => $this->numGpu,
            'num_thread' => $this->numThreads,
            'num_ctx' => 3072,
            'num_predict' => $defaultNumPredict,
            'temperature' => 0.3,
            'repeat_penalty' => 1.18,
            'repeat_last_n' => 128,
            'top_p' => 0.9,
            'top_k' => 40,
        ], $extraOptions);
    }

    /**
     * Build ChatML prompt with empty think block so qwen3-vl skips chain-of-thought stalls.
     */
    private function buildChatMLPrompt(array $messages): string {
        $prompt = '';
        foreach ($messages as $msg) {
            $role = $msg['role'];
            $content = $msg['content'];
            $prompt .= "<|im_start|>{$role}\n{$content}<|im_end|>\n";
        }
        return $prompt . "<|im_start|>assistant\n<think>\n</think>\n";
    }

    /**
     * Clean raw model output, removing leaked think blocks or narrator preambles.
     */
    private function cleanModelOutput(string $content, ?string $doneReason = null): string {
        $content = trim($content);
        if (empty($content)) {
            return '';
        }
        if (strpos($content, '</think>') !== false) {
            $content = substr($content, strpos($content, '</think>') + 8);
        }
        $content = preg_replace('/<think>.*?<\/think>/is', '', $content);
        $content = preg_replace('/^(?:(?:The user|First,?\s*(?:I need|let\'s)|Now,?\s*let\'s|Wait|From the dossier|Let me|Okay|As a|I need to|I will|I should)[^\n]*\n*)+/is', '', trim($content));
        $content = self::deduplicateResponse($content);

        // If generation stopped on max token boundary mid-sentence, trim trailing incomplete fragment
        if ($doneReason === 'length' && !preg_match('/[.!?।\n]$/u', $content)) {
            $lastTerminator = max(
                (int)mb_strrpos($content, '.'),
                (int)mb_strrpos($content, '!'),
                (int)mb_strrpos($content, '?')
            );
            if ($lastTerminator > (int)(mb_strlen($content) * 0.6)) {
                $content = trim(mb_substr($content, 0, $lastTerminator + 1));
            }
        }

        return $content;
    }

    /**
     * General chat completion (non-streaming).
     */
    public function chat(array $messages, array $extraOptions = []): array {
        $payload = [
            'model' => $this->model,
            'prompt' => $this->buildChatMLPrompt($messages),
            'raw' => true,
            'keep_alive' => '30m',
            'options' => $this->defaultOptions($extraOptions, 1200),
            'stream' => false
        ];

        return $this->sendGenerateRequest($payload);
    }

    /**
     * General chat completion with live token streaming callback.
     */
    public function chatStream(array $messages, callable $onDelta, array $extraOptions = []): array {
        $payload = [
            'model' => $this->model,
            'prompt' => $this->buildChatMLPrompt($messages),
            'raw' => true,
            'keep_alive' => '30m',
            'options' => $this->defaultOptions($extraOptions, 1200),
            'stream' => true
        ];

        return $this->sendStreamingNdjsonRequest("{$this->baseUrl}/api/generate", $payload, false, $onDelta);
    }

    private function sendGenerateRequest(array $payload): array {
        @set_time_limit(300);
        @ini_set('max_execution_time', '300');

        $ch = curl_init("{$this->baseUrl}/api/generate");
        curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
        curl_setopt($ch, CURLOPT_POST, true);
        curl_setopt($ch, CURLOPT_TIMEOUT, 240);
        curl_setopt($ch, CURLOPT_HTTPHEADER, [
            'Content-Type: application/json',
            'Accept: application/json'
        ]);
        curl_setopt($ch, CURLOPT_POSTFIELDS, json_encode($payload));

        $t0 = microtime(true);
        $raw = curl_exec($ch);
        $elapsed = round(microtime(true) - $t0, 2);
        $httpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
        $error = curl_error($ch);
        curl_close($ch);

        if ($httpCode !== 200 || empty($raw)) {
            $errMsg = $error ?: "Ollama returned HTTP {$httpCode}";
            return [
                'success' => false,
                'error' => $errMsg,
                'raw' => $raw,
                'elapsed' => $elapsed
            ];
        }

        $data = json_decode($raw, true);
        $doneReason = $data['done_reason'] ?? null;
        $content = $this->cleanModelOutput($data['response'] ?? '', $doneReason);

        return [
            'success' => true,
            'content' => $content,
            'model' => $data['model'] ?? $this->model,
            'done_reason' => $doneReason,
            'total_duration' => $data['total_duration'] ?? 0,
            'eval_count' => $data['eval_count'] ?? 0,
            'elapsed' => $elapsed
        ];
    }

    /**
     * Multimodal image analysis (6-section clinical format).
     */
    public function analyzeImage(string $imageBase64, string $prompt = '', array $petContext = []): array {
        $payload = $this->buildImagePayload($imageBase64, $prompt, $petContext, false);
        return $this->sendChatRequest($payload);
    }

    /**
     * Streaming multimodal image analysis.
     */
    public function analyzeImageStream(string $imageBase64, string $prompt, array $petContext, callable $onDelta): array {
        $payload = $this->buildImagePayload($imageBase64, $prompt, $petContext, true);
        return $this->sendStreamingNdjsonRequest("{$this->baseUrl}/api/chat", $payload, true, $onDelta);
    }

    /**
     * Multimodal video storyboard analysis (multiple extracted frames composed into a labeled grid).
     */
    public function analyzeVideoFrames(string $storyboardBase64, string $prompt = '', array $petContext = [], int $frameCount = 4, float $durationSeconds = 0.0): array {
        $payload = $this->buildVideoPayload($storyboardBase64, $prompt, $petContext, $frameCount, $durationSeconds, false);
        return $this->sendChatRequest($payload);
    }

    /**
     * Streaming multimodal video storyboard analysis.
     */
    public function analyzeVideoFramesStream(string $storyboardBase64, string $prompt, array $petContext, int $frameCount, float $durationSeconds, callable $onDelta): array {
        $payload = $this->buildVideoPayload($storyboardBase64, $prompt, $petContext, $frameCount, $durationSeconds, true);
        return $this->sendStreamingNdjsonRequest("{$this->baseUrl}/api/chat", $payload, true, $onDelta);
    }

    private function buildImagePayload(string $imageBase64, string $prompt, array $petContext, bool $stream): array {
        $petName = $petContext['name'] ?? 'the pet';
        $petSpecies = $petContext['species'] ?? 'pet';
        $petAge = $petContext['age_years'] ?? ($petContext['age'] ?? 'unknown age');
        $petBreed = $petContext['breed'] ?? 'unknown breed';
        $petWeight = !empty($petContext['weight_kg']) ? "{$petContext['weight_kg']} kg" : 'unknown weight';

        $systemPrompt = "You are a professional, compassionate veterinary AI assistant specializing in visual clinical triage and pet care guidance.
Pet Context: Name: {$petName}, Species: {$petSpecies}, Breed: {$petBreed}, Age: {$petAge}, Weight: {$petWeight}.

CRITICAL DIRECTIVES:
1. Examine the image carefully for visible anatomy, skin/coat condition, wounds, rashes, swelling, eye/ear discharge, parasites, posture, or discomfort.
2. ONLY if NO animal or pet appears anywhere in the photo (e.g., only humans, scenery, cars, documents, or electronics), reply with ONLY:
\"I'm a pet care assistant, so I can only analyze pet-related images.\"
   IMPORTANT: Whenever ANY dog, cat, bird, rabbit, or animal is visible—even if healthy, blurry, or a different breed/species than {$petName}—ALWAYS provide the complete 6-section analysis.
3. If the image is too blurry, dark, cropped, or unclear to evaluate safely, clearly explain what cannot be seen and politely ask the user for a clearer, well-lit photo.
4. NEVER claim that visual inspection alone gives a confirmed medical diagnosis or laboratory certainty.
5. Severity selection rules:
   - Emergency warning signs: active/heavy bleeding, severe respiratory distress, pale/blue gums, collapse, seizures, severe trauma, poisoning, or major eye rupture.
   - High concern: open infected wounds, severe swelling, persistent vomiting/diarrhea signs, intense pain/immobility.
   - Moderate concern: localized rash, ear redness, mild limping/swelling, flaky patches, scabs needing prompt vet check.
   - Low concern: healthy coat/posture or very minor superficial irritation suitable for careful home monitoring.

Provide a clear, complete, concise English report (2-3 crisp bullets per heading, zero filler) using EXACTLY these 6 numbered headings:

1. Pet Identification:
[Identify the animal species, approximate breed characteristics if visible, and coat/body features]

2. Image Observations:
[Describe visible signs clearly: coat, skin, eyes, ears, paws, wounds, swelling, posture, or normal healthy appearance]

3. Possible Health Conditions:
[List possible non-definitive causes or differential considerations a veterinarian would check, or state clearly if the pet looks healthy/unclear]

4. Severity:
[Pick one: Low concern / Moderate concern / High concern / Emergency warning signs] - [1-2 sentence explanation of why]

5. Recommended Actions:
[Practical, safe immediate home care and monitoring steps, plus what to avoid doing]

6. Veterinary Advice:
[When to book a routine checkup vs urgent/emergency clinic visit, and specific red-flag symptoms to watch for]";

        $userContent = trim($prompt);
        if (empty($userContent)) {
            $userContent = "Please analyze this image of {$petName} ({$petSpecies}) thoroughly using all 6 sections.";
        }

        // Trailing assistant prefill disables prolonged hidden <think> reasoning on qwen3-vl:2b
        $messages = [
            ['role' => 'system', 'content' => $systemPrompt],
            ['role' => 'user', 'content' => $userContent, 'images' => [$imageBase64]],
            ['role' => 'assistant', 'content' => "<think>\n</think>\n"]
        ];

        return [
            'model' => $this->model,
            'messages' => $messages,
            'keep_alive' => '30m',
            'options' => $this->defaultOptions(['temperature' => 0.25], 1200),
            'stream' => $stream
        ];
    }

    private function buildVideoPayload(string $storyboardBase64, string $prompt, array $petContext, int $frameCount, float $durationSeconds, bool $stream): array {
        $petName = $petContext['name'] ?? 'the pet';
        $petSpecies = $petContext['species'] ?? 'pet';
        $petAge = $petContext['age_years'] ?? ($petContext['age'] ?? 'unknown age');
        $petBreed = $petContext['breed'] ?? 'unknown breed';
        $petWeight = !empty($petContext['weight_kg']) ? "{$petContext['weight_kg']} kg" : 'unknown weight';
        $durationLabel = $durationSeconds > 0 ? round($durationSeconds, 1) . " seconds" : "short clip";

        $systemPrompt = "You are a professional, compassionate veterinary AI assistant analyzing a sequence of {$frameCount} chronological video frames ({$durationLabel} clip) arranged in a grid (Frame 1 to Frame {$frameCount}).
Pet Context: Name: {$petName}, Species: {$petSpecies}, Breed: {$petBreed}, Age: {$petAge}, Weight: {$petWeight}.

CRITICAL DIRECTIVES:
1. Compare Frame 1 through Frame {$frameCount} to observe posture changes, gait/limping, breathing effort, scratching/itching, shaking, lethargy, swelling, coat condition, or visible distress.
2. Remember you are inspecting extracted still frames without audio or full continuous motion. Be transparent about what the still frames do or do not clearly show, and NEVER claim to have heard sounds or performed a definitive medical exam.
3. ONLY if NO animal or pet appears anywhere in the frames, reply with ONLY:
\"I'm a pet care assistant, so I can only analyze pet-related images.\"
   IMPORTANT: Whenever ANY animal is visible in the frames—even if calm, healthy, stationary, or a different breed/species than {$petName}—ALWAYS provide the complete 6-section analysis.
4. If the frames are blurry, too dark, or unclear, politely state that limitation and ask for a clearer, well-lit clip or photo.

Provide a clear, complete, concise English report (2-3 crisp bullets per heading, zero filler) using EXACTLY these 6 numbered headings:

1. Pet Identification:
[Identify the pet species, visible features, and note this assessment is based on {$frameCount} extracted video frames]

2. Image Observations:
[Describe visible appearance, movement/posture progression across Frame 1..Frame {$frameCount}, breathing, limping, coat/skin, or behavioral signs]

3. Possible Health Conditions:
[List possible considerations associated with the observed behavior, gait, posture, or visible signs]

4. Severity:
[Pick one: Low concern / Moderate concern / High concern / Emergency warning signs] - [Explain clearly why]

5. Recommended Actions:
[Practical immediate observation, rest, safety, and comfort steps]

6. Veterinary Advice:
[State clearly that video frame analysis cannot replace an in-person veterinary physical exam, and list urgent red flags requiring prompt or emergency care]";

        $userContent = trim($prompt);
        if (empty($userContent)) {
            $userContent = "Please analyze these {$frameCount} chronological frames from a {$durationLabel} video of {$petName} ({$petSpecies}) using all 6 sections.";
        }

        $messages = [
            ['role' => 'system', 'content' => $systemPrompt],
            ['role' => 'user', 'content' => $userContent, 'images' => [$storyboardBase64]],
            ['role' => 'assistant', 'content' => "<think>\n</think>\n"]
        ];

        return [
            'model' => $this->model,
            'messages' => $messages,
            'keep_alive' => '30m',
            'options' => $this->defaultOptions(['temperature' => 0.25], 1200),
            'stream' => $stream
        ];
    }

    /**
     * Streams NDJSON from Ollama (/api/generate or /api/chat) and fires $onDelta per clean text chunk.
     */
    private function sendStreamingNdjsonRequest(string $url, array $payload, bool $isChatEndpoint, callable $onDelta): array {
        @set_time_limit(300);
        @ini_set('max_execution_time', '300');

        $buffer = '';
        $accumulated = '';
        $inThinkBlock = false;
        $evalCount = 0;
        $totalDuration = 0;
        $doneReason = null;
        $modelName = $this->model;
        $streamError = null;
        $emittedAny = false;

        $ch = curl_init($url);
        curl_setopt($ch, CURLOPT_POST, true);
        curl_setopt($ch, CURLOPT_TIMEOUT, 240);
        curl_setopt($ch, CURLOPT_HTTPHEADER, [
            'Content-Type: application/json',
            'Accept: application/x-ndjson'
        ]);
        curl_setopt($ch, CURLOPT_POSTFIELDS, json_encode($payload));
        curl_setopt($ch, CURLOPT_WRITEFUNCTION, function ($ch, $chunk) use (
            &$buffer, &$accumulated, &$inThinkBlock, &$evalCount, &$totalDuration,
            &$doneReason, &$modelName, &$streamError, &$emittedAny, $isChatEndpoint, $onDelta
        ) {
            $buffer .= $chunk;
            while (($nlPos = strpos($buffer, "\n")) !== false) {
                $line = trim(substr($buffer, 0, $nlPos));
                $buffer = substr($buffer, $nlPos + 1);
                if ($line === '') continue;

                $item = json_decode($line, true);
                if (!is_array($item)) continue;

                if (!empty($item['error'])) {
                    $streamError = $item['error'];
                    continue;
                }

                if (!empty($item['model'])) {
                    $modelName = $item['model'];
                }

                $piece = $isChatEndpoint ? ($item['message']['content'] ?? '') : ($item['response'] ?? '');
                if ($piece !== '') {
                    if (strpos($piece, '<think>') !== false) {
                        $inThinkBlock = true;
                        $piece = preg_replace('/<think>.*$/is', '', $piece);
                    }
                    if ($inThinkBlock) {
                        if (strpos($piece, '</think>') !== false) {
                            $inThinkBlock = false;
                            $piece = substr($piece, strpos($piece, '</think>') + 8);
                        } else {
                            $piece = '';
                        }
                    } elseif (strpos($piece, '</think>') !== false) {
                        $piece = substr($piece, strpos($piece, '</think>') + 8);
                    }

                    $piece = preg_replace('/[\x{4e00}-\x{9fff}]+/u', '', $piece);
                    if ($piece !== '') {
                        if (!$emittedAny) {
                            $piece = ltrim($piece);
                        }
                        if ($piece !== '') {
                            $emittedAny = true;
                            $accumulated .= $piece;
                            $onDelta($piece);
                        }
                    }
                }

                if (!empty($item['done'])) {
                    $evalCount = $item['eval_count'] ?? $evalCount;
                    $totalDuration = $item['total_duration'] ?? $totalDuration;
                    $doneReason = $item['done_reason'] ?? $doneReason;
                }
            }
            return strlen($chunk);
        });

        $t0 = microtime(true);
        $ok = curl_exec($ch);
        $elapsed = round(microtime(true) - $t0, 2);
        $httpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
        $curlError = curl_error($ch);
        curl_close($ch);

        if ($ok === false || $httpCode !== 200 || $streamError !== null) {
            return [
                'success' => false,
                'error' => $streamError ?: ($curlError ?: "Ollama returned HTTP {$httpCode}"),
                'elapsed' => $elapsed
            ];
        }

        $clean = $this->cleanModelOutput($accumulated, $doneReason);
        return [
            'success' => true,
            'content' => $clean,
            'model' => $modelName,
            'done_reason' => $doneReason,
            'total_duration' => $totalDuration,
            'eval_count' => $evalCount,
            'elapsed' => $elapsed
        ];
    }

    private function sendChatRequest(array $payload): array {
        @set_time_limit(300);
        @ini_set('max_execution_time', '300');

        $ch = curl_init("{$this->baseUrl}/api/chat");
        curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
        curl_setopt($ch, CURLOPT_POST, true);
        curl_setopt($ch, CURLOPT_TIMEOUT, 240);
        curl_setopt($ch, CURLOPT_HTTPHEADER, [
            'Content-Type: application/json',
            'Accept: application/json'
        ]);
        curl_setopt($ch, CURLOPT_POSTFIELDS, json_encode($payload));

        $t0 = microtime(true);
        $raw = curl_exec($ch);
        $elapsed = round(microtime(true) - $t0, 2);
        $httpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
        $error = curl_error($ch);
        curl_close($ch);

        if ($httpCode !== 200 || empty($raw)) {
            $errMsg = $error ?: "Ollama returned HTTP {$httpCode}";
            return [
                'success' => false,
                'error' => $errMsg,
                'raw' => $raw,
                'elapsed' => $elapsed
            ];
        }

        $data = json_decode($raw, true);
        $doneReason = $data['done_reason'] ?? null;
        $content = $this->cleanModelOutput($data['message']['content'] ?? '', $doneReason);

        // Fallback: if model's reasoning filled thinking before final content tag
        if (empty($content) && !empty($data['message']['thinking'])) {
            $thinking = trim($data['message']['thinking']);
            
            // Extract drafted final answer if marked inside thinking
            if (preg_match('/(?:Final answer|Response|Here is the response|In summary|Summary|Here are the|Answer|Advice)[:\s*\n]+(.*)$/is', $thinking, $match)) {
                $content = trim($match[1]);
            } elseif (preg_match('/((?:#{1,3}|\*|\-)\s+[^\n]+.*)$/is', $thinking, $match)) {
                $content = trim($match[1]);
            } elseif (preg_match('/((?:For |If |Common |Rabbits |Dogs |Cats |Safe |To care |When to ).*)$/is', $thinking, $match)) {
                $content = trim($match[1]);
            } else {
                // Strip all third-person monologue sentences
                $cleaned = preg_replace('/^(?:(?:The user|First,? I|Wait,?|From the dossier|Let me|Okay,?|Hmm,?)[^\n]*\n*)+/is', '', $thinking);
                $content = !empty(trim($cleaned)) ? trim($cleaned) : $thinking;
            }
            $content = self::deduplicateResponse($content);
        }

        return [
            'success' => true,
            'content' => $content,
            'thinking' => $data['message']['thinking'] ?? null,
            'model' => $data['model'] ?? $this->model,
            'done_reason' => $doneReason,
            'total_duration' => $data['total_duration'] ?? 0,
            'eval_count' => $data['eval_count'] ?? 0,
            'elapsed' => $elapsed
        ];
    }

    /**
     * Deduplicates repeating paragraphs, looping sentences, and duplicate sections
     */
    public static function deduplicateResponse(string $text): string {
        $text = trim($text);
        if (empty($text)) {
            return '';
        }

        // Clean out CJK Chinese characters accidentally emitted by multilingual 2B models
        $text = preg_replace('/[\x{4e00}-\x{9fff}]+/u', '', $text);

        // Split by paragraphs
        $paragraphs = preg_split("/(\r\n|\n|\r){2,}/u", $text);
        $seen = [];
        $unique = [];

        foreach ($paragraphs as $para) {
            $trimmed = trim($para);
            if (empty($trimmed)) continue;

            // Normalized representation for paragraph deduplication
            $norm = mb_strtolower(preg_replace('/[\s\p{P}]+/u', '', $trimmed), 'UTF-8');
            if (mb_strlen($norm) > 10 && isset($seen[$norm])) {
                // Duplicate paragraph found, skip it!
                continue;
            }
            $seen[$norm] = true;

            // Check if there are duplicate repeating sentences inside this paragraph
            $sentences = preg_split('/(?<=[.!?।॥\n])\s+/u', $trimmed);
            if (count($sentences) > 2) {
                $seenS = [];
                $uniqueS = [];
                foreach ($sentences as $s) {
                    $trimS = trim($s);
                    if (empty($trimS)) continue;
                    $normS = mb_strtolower(preg_replace('/[\s\p{P}]+/u', '', $trimS), 'UTF-8');
                    if (mb_strlen($normS) > 8 && isset($seenS[$normS])) {
                        continue;
                    }
                    $seenS[$normS] = true;
                    $uniqueS[] = $trimS;
                }
                $trimmed = implode(' ', $uniqueS);
            }

            $unique[] = $trimmed;
        }

        $result = implode("\n\n", $unique);

        // Ensure headers appear at most once
        $tamilHeader = '**தமிழ் பதில்:**';
        $p1 = mb_strpos($result, $tamilHeader);
        if ($p1 !== false) {
            $p2 = mb_strpos($result, $tamilHeader, $p1 + mb_strlen($tamilHeader));
            if ($p2 !== false) {
                $result = trim(mb_substr($result, 0, $p2));
            }
        }

        $engHeader = '**English Answer:**';
        $ep1 = mb_strpos($result, $engHeader);
        if ($ep1 !== false) {
            $ep2 = mb_strpos($result, $engHeader, $ep1 + mb_strlen($engHeader));
            if ($ep2 !== false) {
                $result = trim(mb_substr($result, 0, $ep2));
            }
        }

        return trim($result);
    }
}
