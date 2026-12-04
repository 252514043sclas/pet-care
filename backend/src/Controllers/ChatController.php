<?php

declare(strict_types=1);

namespace App\Controllers;

use App\Services\OllamaService;
use App\Services\SearchService;
use App\Services\TranslationService;
use App\Utils\Database;
use App\Utils\Response;
use App\Utils\Validator;
use PDO;

class ChatController {
    public const NON_PET_RESPONSE = "I'm your Pet Care AI assistant. I can help you with questions related to pets and their care.";
    public const NON_PET_IMAGE_RESPONSE = "I'm a pet care assistant, so I can only analyze pet-related images.";

    private OllamaService $ollama;
    private SearchService $searchService;
    private TranslationService $translationService;

    public function __construct() {
        $this->ollama = new OllamaService();
        $this->searchService = new SearchService();
        $this->translationService = new TranslationService();
    }

    /**
     * GET /api/chat/conversations
     * List all chat conversations for the current user
     */
    public function conversations(array $currentUser): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];

        $stmt = $pdo->prepare('
            SELECT c.id, c.user_id, c.pet_id, c.title, c.language, c.created_at, c.updated_at,
                   COUNT(m.id) as message_count,
                   (SELECT message FROM chat_messages WHERE conversation_id = c.id ORDER BY id DESC LIMIT 1) as last_message,
                   (SELECT created_at FROM chat_messages WHERE conversation_id = c.id ORDER BY id DESC LIMIT 1) as last_message_at
            FROM chat_conversations c
            LEFT JOIN chat_messages m ON m.conversation_id = c.id
            WHERE c.user_id = :uid
            GROUP BY c.id
            ORDER BY c.updated_at DESC, c.id DESC
        ');
        $stmt->execute([':uid' => $userId]);
        $rows = $stmt->fetchAll(PDO::FETCH_ASSOC);

        Response::success($rows, 'Conversations retrieved');
    }

    /**
     * POST /api/chat/conversations
     * Create a new chat conversation session
     */
    public function createConversation(array $currentUser, array $input): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $title = trim((string)($input['title'] ?? '')) ?: 'New Chat';
        $petId = !empty($input['pet_id']) ? (int)$input['pet_id'] : null;
        $language = trim((string)($input['language'] ?? 'en'));

        $stmt = $pdo->prepare('
            INSERT INTO chat_conversations (user_id, pet_id, title, language, created_at, updated_at)
            VALUES (:uid, :pid, :title, :lang, NOW(), NOW())
        ');
        $stmt->execute([
            ':uid' => $userId,
            ':pid' => $petId,
            ':title' => $title,
            ':lang' => $language
        ]);

        $id = (int)$pdo->lastInsertId();

        Response::success([
            'id' => $id,
            'user_id' => $userId,
            'pet_id' => $petId,
            'title' => $title,
            'language' => $language,
            'message_count' => 0,
            'created_at' => date('Y-m-d H:i:s'),
            'updated_at' => date('Y-m-d H:i:s')
        ], 'Conversation created', 201);
    }

    /**
     * GET /api/chat/conversations/{id}
     * Get specific conversation details and all its messages
     */
    public function getConversation(array $currentUser, int $id): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];

        $convStmt = $pdo->prepare('SELECT * FROM chat_conversations WHERE id = :id AND user_id = :uid');
        $convStmt->execute([':id' => $id, ':uid' => $userId]);
        $conv = $convStmt->fetch(PDO::FETCH_ASSOC);

        if (!$conv) {
            Response::notFound('Conversation not found');
            return;
        }

        $msgStmt = $pdo->prepare('
            SELECT id, conversation_id, user_id, pet_id, sender, message, image_url, message_type, sources, analysis_metadata, created_at
            FROM chat_messages
            WHERE conversation_id = :cid AND user_id = :uid
            ORDER BY id ASC
        ');
        $msgStmt->execute([':cid' => $id, ':uid' => $userId]);
        $messages = $msgStmt->fetchAll(PDO::FETCH_ASSOC);

        foreach ($messages as &$m) {
            $m['sources'] = !empty($m['sources']) ? json_decode($m['sources'], true) : [];
            $m['analysis_metadata'] = !empty($m['analysis_metadata']) ? json_decode($m['analysis_metadata'], true) : null;
        }

        $conv['messages'] = $messages;
        Response::success($conv, 'Conversation retrieved');
    }

    /**
     * DELETE /api/chat/conversations/{id}
     * Delete a conversation and all its messages
     */
    public function deleteConversation(array $currentUser, int $id): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];

        $checkStmt = $pdo->prepare('SELECT id FROM chat_conversations WHERE id = :id AND user_id = :uid');
        $checkStmt->execute([':id' => $id, ':uid' => $userId]);
        if (!$checkStmt->fetch()) {
            Response::notFound('Conversation not found');
            return;
        }

        // Clean up any images associated with this conversation
        $imgStmt = $pdo->prepare('SELECT image_url FROM chat_messages WHERE conversation_id = :cid AND user_id = :uid AND image_url IS NOT NULL');
        $imgStmt->execute([':cid' => $id, ':uid' => $userId]);
        $images = $imgStmt->fetchAll(PDO::FETCH_COLUMN);
        foreach ($images as $imgRel) {
            $fullPath = __DIR__ . '/../../public' . $imgRel;
            if (file_exists($fullPath)) {
                @unlink($fullPath);
            }
        }

        // Delete conversation (foreign key cascade deletes chat_messages)
        $delStmt = $pdo->prepare('DELETE FROM chat_conversations WHERE id = :id AND user_id = :uid');
        $delStmt->execute([':id' => $id, ':uid' => $userId]);

        Response::success([
            'id' => $id,
            'deleted' => true
        ], 'Conversation deleted successfully');
    }

    /**
     * GET /api/health
     * Check system, database, and AI model health
     */
    public function health(): void {
        $dbStatus = 'unknown';
        try {
            $pdo = Database::getConnection();
            $pdo->query('SELECT 1');
            $dbStatus = 'connected';
        } catch (\Exception $e) {
            $dbStatus = 'error: ' . $e->getMessage();
        }

        $ollamaHealth = $this->ollama->getHealth();

        Response::success([
            'status' => ($dbStatus === 'connected' && $ollamaHealth['status'] === 'online') ? 'healthy' : 'degraded',
            'database' => $dbStatus,
            'ai_service' => $ollamaHealth,
            'server_time' => date('Y-m-d H:i:s'),
            'search_provider' => getenv('TAVILY_API_KEY') ? 'tavily' : (getenv('BRAVE_API_KEY') ? 'brave' : 'trusted_live_fallback')
        ], 'System health check completed');
    }

    /**
     * POST /api/chat
     * Conversational pet-care chat with optional web-search augmentation
     */
    /**
     * Resolve an existing user-owned conversation (preserving or immediately switching language)
     * or create a new conversation with the detected language.
     */
    private function resolveOrCreateConversation(
        PDO $pdo,
        int $userId,
        ?int $petId,
        ?int $conversationId,
        string $titleSeed,
        string $languageProbeText
    ): array {
        if ($conversationId !== null) {
            $checkStmt = $pdo->prepare('SELECT id, title, language FROM chat_conversations WHERE id = :cid AND user_id = :uid');
            $checkStmt->execute([':cid' => $conversationId, ':uid' => $userId]);
            $conv = $checkStmt->fetch(PDO::FETCH_ASSOC);
            if ($conv) {
                $existingLang = ($conv['language'] ?? 'en') === 'ta' ? 'ta' : 'en';
                $targetLang = $this->detectLanguageMode($languageProbeText, $existingLang);
                $updConv = $pdo->prepare('UPDATE chat_conversations SET updated_at = NOW(), language = :lang WHERE id = :cid');
                $updConv->execute([':lang' => $targetLang, ':cid' => $conversationId]);
                return ['id' => (int)$conv['id'], 'title' => $conv['title'], 'language' => $targetLang];
            }
        }

        $targetLang = $this->detectLanguageMode($languageProbeText, 'en');
        $convTitle = $this->generateConversationTitle($titleSeed);
        $createConvStmt = $pdo->prepare('
            INSERT INTO chat_conversations (user_id, pet_id, title, language, created_at, updated_at)
            VALUES (:uid, :pid, :title, :lang, NOW(), NOW())
        ');
        $createConvStmt->execute([
            ':uid' => $userId,
            ':pid' => $petId,
            ':title' => $convTitle,
            ':lang' => $targetLang
        ]);
        return ['id' => (int)$pdo->lastInsertId(), 'title' => $convTitle, 'language' => $targetLang];
    }

    /**
     * Trims previous turns to compact plain-text summaries for fast Ollama context windows.
     */
    private function buildCompactModelHistory(array $history, int $maxTurns = 4): array {
        $recent = count($history) > $maxTurns ? array_slice($history, -$maxTurns) : $history;
        $compact = [];
        foreach ($recent as $h) {
            $msg = (string)$h['message'];
            // Strip legacy bilingual headers if reading older chat history rows
            foreach (['**தமிழ் பதில்:**', '**தமிழ் விளக்கம்:**'] as $marker) {
                $pos = mb_strpos($msg, $marker);
                if ($pos !== false) {
                    $msg = mb_substr($msg, 0, $pos);
                    break;
                }
            }
            $msg = trim(str_replace(['**English Answer:**', '**English Explanation:**'], '', $msg));
            if (mb_strlen($msg) > 280) {
                $msg = mb_substr($msg, 0, 280) . '...';
            }
            if ($msg !== '') {
                $compact[] = [
                    'role' => $h['sender'] === 'user' ? 'user' : 'assistant',
                    'content' => $msg
                ];
            }
        }
        return $compact;
    }

    /**
     * Finalizes the AI answer strictly in the single requested/detected language (no dual bilingual blocks).
     */
    private function finalizeSingleLanguageResponse(string $aiContent, string $targetLang): string {
        $aiContent = preg_replace('/^I\'m a pet care assistant[^\n.]*[.\n]*/i', '', $aiContent);
        $cleanEn = trim(str_replace(
            ['**English Answer:**', '**English Explanation:**', '**தமிழ் பதில்:**', '**தமிழ் விளக்கம்:**'],
            '',
            $aiContent
        ));
        $cleanEn = OllamaService::deduplicateResponse($cleanEn);

        if ($targetLang === 'ta') {
            $tamilOnly = $this->translationService->englishToTamil($cleanEn);
            return OllamaService::deduplicateResponse($tamilOnly);
        }

        return $cleanEn;
    }

    private function translateVisionMetaIfNeeded(?array $meta, string $targetLang): ?array {
        if ($meta === null || $targetLang !== 'ta') {
            return $meta;
        }
        $translated = $this->translationService->translateFields([
            'pet_type' => (string)($meta['pet_type'] ?? ''),
            'observations' => (string)($meta['observations'] ?? ''),
            'possible_conditions' => (string)($meta['possible_conditions'] ?? ''),
            'severity' => (string)($meta['severity'] ?? ''),
            'recommended_care' => (string)($meta['recommended_care'] ?? ''),
            'vet_recommendation' => (string)($meta['vet_recommendation'] ?? '')
        ], 'en', 'ta');

        $meta['pet_type'] = $translated['pet_type'];
        $meta['observations'] = $translated['observations'];
        $meta['possible_conditions'] = $translated['possible_conditions'];
        $meta['severity'] = $translated['severity'];
        $meta['confidence'] = 'பார்வை அடிப்படையிலான ஆரம்ப மதிப்பீடு';
        $meta['recommended_care'] = $translated['recommended_care'];
        $meta['vet_recommendation'] = $translated['vet_recommendation'];
        return $meta;
    }

    private function statusMessage(string $key, string $targetLang, array $petContext = []): string {
        $petName = !empty($petContext['name']) ? $petContext['name'] : 'your pet';
        if ($targetLang === 'ta') {
            return match ($key) {
                'understand' => 'உங்கள் கேள்வியைப் புரிந்துகொள்கிறேன்...',
                'analyze_pet' => "{$petName} விவரங்களை ஆய்வு செய்கிறேன்...",
                'prepare_answer' => 'தமிழில் முழுமையான பதிலைத் தயாரிக்கிறேன்...',
                'examine_image' => 'படத்தை கவனமாக ஆய்வு செய்கிறேன்...',
                'examine_video' => 'வீடியோ காட்சிகளை ஆய்வு செய்கிறேன்...',
                'finalize_ta' => 'இறுதி தமிழ் பதிலை வடிவமைக்கிறேன்...',
                default => 'செயலாக்குகிறேன்...'
            };
        }
        return match ($key) {
            'understand' => 'Understanding your question...',
            'analyze_pet' => "Analyzing {$petName}'s information...",
            'prepare_answer' => 'Preparing your answer...',
            'examine_image' => 'Examining the uploaded image...',
            'examine_video' => 'Analyzing extracted video frames...',
            default => 'Preparing response...'
        };
    }

    private function localizedDomainRefusal(string $targetLang): string {
        return $targetLang === 'ta'
            ? 'நான் உங்கள் செல்லப்பிராணி பராமரிப்பு உதவியாளர். செல்லப்பிராணிகள் மற்றும் அவற்றின் பராமரிப்பு தொடர்பான கேள்விகளுக்கு மட்டுமே என்னால் உதவ முடியும்.'
            : self::NON_PET_RESPONSE;
    }

    private function localizedMediaRefusal(string $targetLang): string {
        return $targetLang === 'ta'
            ? 'நான் செல்லப்பிராணி பராமரிப்பு உதவியாளர் என்பதால், செல்லப்பிராணிகள் தொடர்பான படங்களை மட்டுமே பகுப்பாய்வு செய்ய முடியும்.'
            : self::NON_PET_IMAGE_RESPONSE;
    }

    /**
     * Validates, decodes, and saves uploaded image or video storyboard frame image under /uploads/chat/.
     */
    private function decodeAndStoreChatImage(string $rawImage, string $prefix = 'chat_'): array {
        $cleanBase64 = $rawImage;
        if (preg_match('/^data:image\/(\w+);base64,/', $rawImage)) {
            $cleanBase64 = substr($rawImage, strpos($rawImage, ',') + 1);
        }

        $decoded = base64_decode($cleanBase64, true);
        if ($decoded === false) {
            Response::error('Invalid base64 image data', 422);
        }
        if (strlen($decoded) > 8 * 1024 * 1024) {
            Response::error('Media file exceeds the 8 MB maximum frame limit', 413);
        }

        $imageFileName = $prefix . time() . '_' . bin2hex(random_bytes(6)) . '.jpg';
        $uploadDir = __DIR__ . '/../../public/uploads/chat/';
        if (!is_dir($uploadDir)) {
            mkdir($uploadDir, 0777, true);
        }
        file_put_contents($uploadDir . $imageFileName, $decoded);

        return [
            'base64' => $cleanBase64,
            'url' => '/uploads/chat/' . $imageFileName
        ];
    }

    private function beginSseStream(): void {
        while (ob_get_level() > 0) {
            @ob_end_clean();
        }
        @ob_implicit_flush(true);
        @set_time_limit(300);
        @ini_set('max_execution_time', '300');
        @ini_set('zlib.output_compression', '0');

        header('Content-Type: text/event-stream; charset=utf-8');
        header('Cache-Control: no-cache, no-store, must-revalidate');
        header('Connection: close');
        header('X-Accel-Buffering: no');
    }

    private function emitSseEvent(string $type, array $data = []): void {
        $payload = array_merge(['type' => $type], $data);
        echo 'data: ' . json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES) . "\n\n";
        if (ob_get_level() > 0) {
            @ob_flush();
        }
        @flush();
    }

    /**
     * Translates user Tamil/Tanglish input into clear English context for Ollama.
     */
    private function normalizeUserQueryForModel(string $userMessage): string {
        $isTamilScript = (bool)preg_match('/[\x{0B80}-\x{0BFF}]/u', $userMessage);
        if ($isTamilScript) {
            $enMeaning = $this->translationService->tamilToEnglish($userMessage);
            if (!empty($enMeaning) && $enMeaning !== $userMessage) {
                return "{$userMessage} (English translation: {$enMeaning})";
            }
            return $userMessage;
        }
        $tanglishMeaning = $this->translationService->normalizeTanglish($userMessage);
        return $tanglishMeaning !== $userMessage
            ? "{$userMessage} (Interpreted meaning: {$tanglishMeaning})"
            : $userMessage;
    }

    public function chat(array $currentUser, array $input): void {
        $this->handleChatRequest($currentUser, $input, false);
    }

    /**
     * POST /api/chat/stream
     * Live SSE streaming bilingual pet care chat endpoint
     */
    public function chatStream(array $currentUser, array $input): void {
        $this->handleChatRequest($currentUser, $input, true);
    }

    private function handleChatRequest(array $currentUser, array $input, bool $stream): void {
        $errors = Validator::validate($input, [
            'message' => 'required|min:1',
        ]);
        if (!empty($errors)) {
            Response::error('Validation failed', 422, $errors);
        }

        $userMessage = trim((string)$input['message']);
        $petId = !empty($input['pet_id']) ? (int)$input['pet_id'] : null;
        $enableSearch = isset($input['enable_search']) ? (bool)$input['enable_search'] : true;
        $conversationId = !empty($input['conversation_id']) ? (int)$input['conversation_id'] : null;

        $pdo = Database::getConnection();
        $petContext = $this->resolvePetContext($pdo, (int)$currentUser['id'], $petId);
        $actualPetId = $petContext['id'] ?? $petId;

        $conv = $this->resolveOrCreateConversation($pdo, (int)$currentUser['id'], $actualPetId, $conversationId, $userMessage, $userMessage);
        $conversationId = $conv['id'];
        $convTitle = $conv['title'];
        $targetLang = $conv['language'];

        $history = $this->getRecentConversationHistory($pdo, (int)$currentUser['id'], $actualPetId, 6, $conversationId);

        if ($stream) {
            $this->beginSseStream();
            $this->emitSseEvent('status', ['message' => $this->statusMessage('understand', $targetLang, $petContext)]);
        }

        // Strict Domain Check
        if ($this->isUnrelatedToPets($userMessage, $petContext, $history)) {
            $refusal = $this->localizedDomainRefusal($targetLang);
            $userMsgId = $this->saveMessageToDb($pdo, [
                'conversation_id' => $conversationId,
                'user_id' => (int)$currentUser['id'],
                'pet_id' => $actualPetId,
                'sender' => 'user',
                'message' => $userMessage,
                'message_type' => 'text'
            ]);
            $aiMsgId = $this->saveMessageToDb($pdo, [
                'conversation_id' => $conversationId,
                'user_id' => (int)$currentUser['id'],
                'pet_id' => $actualPetId,
                'sender' => 'assistant',
                'message' => $refusal,
                'message_type' => 'text'
            ]);

            $payload = [
                'message' => $refusal,
                'message_id' => $aiMsgId,
                'user_message_id' => $userMsgId,
                'conversation_id' => $conversationId,
                'conversation_title' => $convTitle,
                'language' => $targetLang,
                'sender' => 'assistant',
                'sources' => [],
                'pet' => $petContext,
                'model' => 'pet-domain-guard',
                'elapsed_seconds' => 0.01,
                'timestamp' => date('Y-m-d H:i:s')
            ];

            if ($stream) {
                $this->emitSseEvent('done', ['data' => $payload]);
                exit;
            }
            Response::success($payload, 'Response generated');
            return;
        }

        if ($stream) {
            $this->emitSseEvent('status', ['message' => $this->statusMessage('analyze_pet', $targetLang, $petContext)]);
        }

        $searchResults = [];
        $searchContext = '';
        if ($enableSearch && $this->searchService->needsSearch($userMessage)) {
            try {
                $searchQuery = ($petContext['species'] ?? 'pet') . ' ' . $userMessage;
                $searchResults = $this->searchService->search($searchQuery, 4);
                $searchContext = $this->searchService->formatSearchContext($searchResults);
            } catch (\Exception $e) {
                $searchResults = [];
            }
        }

        $processedUserMessage = $this->normalizeUserQueryForModel($userMessage);
        $systemPrompt = $this->buildSystemPrompt($petContext, $searchContext, $targetLang);

        $messages = [['role' => 'system', 'content' => $systemPrompt]];
        foreach ($this->buildCompactModelHistory($history, 4) as $compactMsg) {
            $messages[] = $compactMsg;
        }
        $messages[] = ['role' => 'user', 'content' => $processedUserMessage];

        $userMsgId = $this->saveMessageToDb($pdo, [
            'conversation_id' => $conversationId,
            'user_id' => (int)$currentUser['id'],
            'pet_id' => $actualPetId,
            'sender' => 'user',
            'message' => $userMessage,
            'message_type' => 'text'
        ]);

        if ($stream) {
            $this->emitSseEvent('status', ['message' => $this->statusMessage('prepare_answer', $targetLang, $petContext)]);
            $aiResult = $this->ollama->chatStream($messages, function (string $delta) use ($targetLang) {
                // Stream English tokens live; hold Tamil until accurate single-pass Tamil output is ready
                if ($targetLang === 'en') {
                    $this->emitSseEvent('delta', ['text' => $delta]);
                }
            });
        } else {
            $aiResult = $this->ollama->chat($messages);
        }

        if (!$aiResult['success']) {
            $fallbackMessage = "I apologize, but the local AI service is currently unavailable (" . ($aiResult['error'] ?? 'timeout') . "). Please verify that Ollama is running and try again.";
            $this->saveMessageToDb($pdo, [
                'conversation_id' => $conversationId,
                'user_id' => (int)$currentUser['id'],
                'pet_id' => $actualPetId,
                'sender' => 'assistant',
                'message' => $fallbackMessage,
                'message_type' => 'error'
            ]);

            if ($stream) {
                $this->emitSseEvent('error', ['message' => $fallbackMessage]);
                exit;
            }
            Response::error($fallbackMessage, 503, [
                'ollama_error' => $aiResult['error'] ?? 'Service Unavailable'
            ]);
        }

        $aiContent = $aiResult['content'];
        if ($this->isAiRefusalResponse($aiContent)) {
            $aiContent = $this->localizedDomainRefusal($targetLang);
        } else {
            if ($stream && $targetLang === 'ta') {
                $this->emitSseEvent('status', ['message' => $this->statusMessage('finalize_ta', $targetLang, $petContext)]);
            }
            $aiContent = $this->finalizeSingleLanguageResponse($aiContent, $targetLang);
        }

        $aiMsgId = $this->saveMessageToDb($pdo, [
            'conversation_id' => $conversationId,
            'user_id' => (int)$currentUser['id'],
            'pet_id' => $actualPetId,
            'sender' => 'assistant',
            'message' => $aiContent,
            'message_type' => !empty($searchResults) ? 'web_search' : 'text',
            'sources' => !empty($searchResults) ? json_encode($searchResults) : null
        ]);

        $payload = [
            'message' => $aiContent,
            'message_id' => $aiMsgId,
            'user_message_id' => $userMsgId,
            'conversation_id' => $conversationId,
            'conversation_title' => $convTitle,
            'language' => $targetLang,
            'sender' => 'assistant',
            'sources' => $searchResults,
            'pet' => $petContext,
            'model' => $aiResult['model'] ?? 'qwen3-vl:2b',
            'elapsed_seconds' => $aiResult['elapsed'] ?? 0,
            'timestamp' => date('Y-m-d H:i:s')
        ];

        if ($stream) {
            $this->emitSseEvent('done', ['data' => $payload]);
            exit;
        }

        Response::success($payload, 'Response generated');
    }

    /**
     * POST /api/chat/image
     * Multimodal pet condition & wound analysis
     */
    public function analyzeImage(array $currentUser, array $input): void {
        $this->handleImageAnalysis($currentUser, $input, false);
    }

    /**
     * POST /api/chat/image/stream
     */
    public function analyzeImageStream(array $currentUser, array $input): void {
        $this->handleImageAnalysis($currentUser, $input, true);
    }

    private function handleImageAnalysis(array $currentUser, array $input, bool $stream): void {
        $errors = Validator::validate($input, [
            'image' => 'required',
        ]);
        if (!empty($errors)) {
            Response::error('Validation failed: image data required', 422, $errors);
        }

        $userPrompt = trim((string)($input['prompt'] ?? ''));
        $petId = !empty($input['pet_id']) ? (int)$input['pet_id'] : null;
        $conversationId = !empty($input['conversation_id']) ? (int)$input['conversation_id'] : null;

        $media = $this->decodeAndStoreChatImage((string)$input['image'], 'chat_img_');
        $cleanBase64 = $media['base64'];
        $imageUrl = $media['url'];

        $pdo = Database::getConnection();
        $petContext = $this->resolvePetContext($pdo, (int)$currentUser['id'], $petId);
        $actualPetId = $petContext['id'] ?? $petId;
        $convSeed = !empty($userPrompt) ? $userPrompt : "Photo check for {$petContext['name']}";
        $conv = $this->resolveOrCreateConversation($pdo, (int)$currentUser['id'], $actualPetId, $conversationId, $convSeed, $userPrompt);
        $conversationId = $conv['id'];
        $targetLang = $conv['language'];

        $userMsgText = !empty($userPrompt)
            ? $userPrompt
            : ($targetLang === 'ta'
                ? 'உடல்நல ஆய்விற்காக செல்லப்பிராணியின் படம் பதிவேற்றப்பட்டது.'
                : 'Uploaded pet image for visual health assessment.');

        $userMsgId = $this->saveMessageToDb($pdo, [
            'conversation_id' => $conversationId,
            'user_id' => (int)$currentUser['id'],
            'pet_id' => $actualPetId,
            'sender' => 'user',
            'message' => $userMsgText,
            'image_url' => $imageUrl,
            'message_type' => 'image_upload'
        ]);

        $modelPrompt = !empty($userPrompt) ? $this->normalizeUserQueryForModel($userPrompt) : '';

        if ($stream) {
            $this->beginSseStream();
            $this->emitSseEvent('status', ['message' => $this->statusMessage('examine_image', $targetLang, $petContext)]);
            $aiResult = $this->ollama->analyzeImageStream($cleanBase64, $modelPrompt, $petContext, function (string $delta) use ($targetLang) {
                if ($targetLang === 'en') {
                    $this->emitSseEvent('delta', ['text' => $delta]);
                }
            });
        } else {
            $aiResult = $this->ollama->analyzeImage($cleanBase64, $modelPrompt, $petContext);
        }

        if (!$aiResult['success']) {
            $errMsg = "AI Vision analysis failed: " . ($aiResult['error'] ?? 'Service error');
            if ($stream) {
                $this->emitSseEvent('error', ['message' => $errMsg]);
                exit;
            }
            Response::error($errMsg, 503);
        }

        $aiContent = $aiResult['content'];
        if ($this->isNonPetImageResponse($aiContent)) {
            $aiContent = $this->localizedMediaRefusal($targetLang);
            $parsedMeta = null;
        } else {
            $parsedMeta = $this->parseVisionResponse($aiContent);
            if ($stream && $targetLang === 'ta') {
                $this->emitSseEvent('status', ['message' => $this->statusMessage('finalize_ta', $targetLang, $petContext)]);
            }
            $aiContent = $this->finalizeSingleLanguageResponse($aiContent, $targetLang);
            $parsedMeta = $this->translateVisionMetaIfNeeded($parsedMeta, $targetLang);
        }

        $aiMsgId = $this->saveMessageToDb($pdo, [
            'conversation_id' => $conversationId,
            'user_id' => (int)$currentUser['id'],
            'pet_id' => $actualPetId,
            'sender' => 'assistant',
            'message' => $aiContent,
            'image_url' => $imageUrl,
            'message_type' => 'image_analysis',
            'analysis_metadata' => $parsedMeta ? json_encode($parsedMeta, JSON_UNESCAPED_UNICODE) : null
        ]);

        $payload = [
            'message' => $aiContent,
            'message_id' => $aiMsgId,
            'user_message_id' => $userMsgId,
            'conversation_id' => $conversationId,
            'conversation_title' => $conv['title'],
            'language' => $targetLang,
            'image_url' => $imageUrl,
            'metadata' => $parsedMeta,
            'pet' => $petContext,
            'model' => $aiResult['model'] ?? 'qwen3-vl:2b',
            'elapsed_seconds' => $aiResult['elapsed'] ?? 0,
            'timestamp' => date('Y-m-d H:i:s')
        ];

        if ($stream) {
            $this->emitSseEvent('done', ['data' => $payload]);
            exit;
        }
        Response::success($payload, 'Image analysis completed');
    }

    /**
     * POST /api/chat/video
     * Multimodal pet behavior / health assessment using chronological video keyframes
     */
    public function analyzeVideo(array $currentUser, array $input): void {
        $this->handleVideoAnalysis($currentUser, $input, false);
    }

    /**
     * POST /api/chat/video/stream
     */
    public function analyzeVideoStream(array $currentUser, array $input): void {
        $this->handleVideoAnalysis($currentUser, $input, true);
    }

    private function handleVideoAnalysis(array $currentUser, array $input, bool $stream): void {
        $rawFrameGrid = (string)($input['storyboard_image'] ?? ($input['image'] ?? ''));
        if (empty(trim($rawFrameGrid))) {
            Response::error('Validation failed: extracted video frames image required', 422);
        }

        $videoSizeBytes = (int)($input['video_size_bytes'] ?? 0);
        if ($videoSizeBytes > 50 * 1024 * 1024) {
            Response::error('Video file exceeds the 50 MB maximum upload limit.', 413);
        }

        $frameCount = max(1, min(6, (int)($input['frame_count'] ?? 4)));
        $durationSeconds = max(0.0, (float)($input['duration_seconds'] ?? 0.0));
        $userPrompt = trim((string)($input['prompt'] ?? ''));
        $petId = !empty($input['pet_id']) ? (int)$input['pet_id'] : null;
        $conversationId = !empty($input['conversation_id']) ? (int)$input['conversation_id'] : null;

        $media = $this->decodeAndStoreChatImage($rawFrameGrid, 'chat_vid_');
        $cleanBase64 = $media['base64'];
        $imageUrl = $media['url'];

        $pdo = Database::getConnection();
        $petContext = $this->resolvePetContext($pdo, (int)$currentUser['id'], $petId);
        $actualPetId = $petContext['id'] ?? $petId;
        $convSeed = !empty($userPrompt) ? $userPrompt : "Video check for {$petContext['name']}";
        $conv = $this->resolveOrCreateConversation($pdo, (int)$currentUser['id'], $actualPetId, $conversationId, $convSeed, $userPrompt);
        $conversationId = $conv['id'];
        $targetLang = $conv['language'];

        $durationText = $durationSeconds > 0 ? round($durationSeconds, 1) . 's' : 'clip';
        $userDisplay = !empty($userPrompt)
            ? $userPrompt
            : ($targetLang === 'ta'
                ? "உடல்நலம் மற்றும் செயல்பாடு ஆய்விற்காக வீடியோ ({$durationText}, {$frameCount} பிரேம்கள்) பதிவேற்றப்பட்டது."
                : "Uploaded pet video ({$durationText}, {$frameCount} keyframes) for health and movement assessment.");

        $userMsgId = $this->saveMessageToDb($pdo, [
            'conversation_id' => $conversationId,
            'user_id' => (int)$currentUser['id'],
            'pet_id' => $actualPetId,
            'sender' => 'user',
            'message' => $userDisplay,
            'image_url' => $imageUrl,
            'message_type' => 'video_upload'
        ]);

        $modelPrompt = !empty($userPrompt) ? $this->normalizeUserQueryForModel($userPrompt) : '';

        if ($stream) {
            $this->beginSseStream();
            $this->emitSseEvent('status', ['message' => $this->statusMessage('examine_video', $targetLang, $petContext)]);
            $aiResult = $this->ollama->analyzeVideoFramesStream(
                $cleanBase64,
                $modelPrompt,
                $petContext,
                $frameCount,
                $durationSeconds,
                function (string $delta) use ($targetLang) {
                    if ($targetLang === 'en') {
                        $this->emitSseEvent('delta', ['text' => $delta]);
                    }
                }
            );
        } else {
            $aiResult = $this->ollama->analyzeVideoFrames($cleanBase64, $modelPrompt, $petContext, $frameCount, $durationSeconds);
        }

        if (!$aiResult['success']) {
            $errMsg = "AI Video frame analysis failed: " . ($aiResult['error'] ?? 'Service error');
            if ($stream) {
                $this->emitSseEvent('error', ['message' => $errMsg]);
                exit;
            }
            Response::error($errMsg, 503);
        }

        $aiContent = $aiResult['content'];
        if ($this->isNonPetImageResponse($aiContent)) {
            $aiContent = $this->localizedMediaRefusal($targetLang);
            $parsedMeta = null;
        } else {
            if (stripos($aiContent, 'cannot replace') === false && stripos($aiContent, 'still frames') === false) {
                $aiContent .= "\n\nNote: This review evaluated {$frameCount} still video frames without audio and cannot replace an in-person veterinary physical examination.";
            }
            $parsedMeta = $this->parseVisionResponse($aiContent);
            if ($stream && $targetLang === 'ta') {
                $this->emitSseEvent('status', ['message' => $this->statusMessage('finalize_ta', $targetLang, $petContext)]);
            }
            $aiContent = $this->finalizeSingleLanguageResponse($aiContent, $targetLang);
            $parsedMeta = $this->translateVisionMetaIfNeeded($parsedMeta, $targetLang);
        }

        $aiMsgId = $this->saveMessageToDb($pdo, [
            'conversation_id' => $conversationId,
            'user_id' => (int)$currentUser['id'],
            'pet_id' => $actualPetId,
            'sender' => 'assistant',
            'message' => $aiContent,
            'image_url' => $imageUrl,
            'message_type' => 'video_analysis',
            'analysis_metadata' => $parsedMeta ? json_encode($parsedMeta, JSON_UNESCAPED_UNICODE) : null
        ]);

        $payload = [
            'message' => $aiContent,
            'message_id' => $aiMsgId,
            'user_message_id' => $userMsgId,
            'conversation_id' => $conversationId,
            'conversation_title' => $conv['title'],
            'language' => $targetLang,
            'image_url' => $imageUrl,
            'metadata' => $parsedMeta,
            'pet' => $petContext,
            'model' => $aiResult['model'] ?? 'qwen3-vl:2b',
            'elapsed_seconds' => $aiResult['elapsed'] ?? 0,
            'timestamp' => date('Y-m-d H:i:s')
        ];

        if ($stream) {
            $this->emitSseEvent('done', ['data' => $payload]);
            exit;
        }
        Response::success($payload, 'Video analysis completed');
    }

    /**
     * POST /api/nutrition
     * Comprehensive pet food, recipe, and nutrition planning
     */
    public function nutrition(array $currentUser, array $input): void {
        $errors = Validator::validate($input, [
            'query' => 'required',
        ]);
        if (!empty($errors)) {
            Response::error('Validation failed', 422, $errors);
        }

        $userQuery = trim((string)$input['query']);
        $petId = !empty($input['pet_id']) ? (int)$input['pet_id'] : null;

        $pdo = Database::getConnection();
        $petContext = $this->resolvePetContext($pdo, (int)$currentUser['id'], $petId);

        $prompt = "The pet owner is asking about pet food, nutrition, or meal planning: \"{$userQuery}\"\n";
        $prompt .= "Please provide a detailed, well-structured nutrition guide including:\n";
        $prompt .= "1. Meal / Recipe suggestions\n";
        $prompt .= "2. Wholesome, safe ingredient list\n";
        $prompt .= "3. Preparation & cooking instructions (ensuring unseasoned, plain preparation)\n";
        $prompt .= "4. Recommended daily feeding frequency & portion guidance based on species and weight\n";
        $prompt .= "5. Critical toxic ingredients to avoid for this species\n";
        $prompt .= "6. Clear veterinary disclaimer advising consultation before permanently changing diet.";

        $systemPrompt = $this->buildSystemPrompt($petContext, '');

        $messages = [
            ['role' => 'system', 'content' => $systemPrompt],
            ['role' => 'user', 'content' => $prompt]
        ];

        // Save User Message
        $userMsgId = $this->saveMessageToDb($pdo, [
            'user_id' => (int)$currentUser['id'],
            'pet_id' => $petId,
            'sender' => 'user',
            'message' => $userQuery,
            'message_type' => 'nutrition'
        ]);

        $aiResult = $this->ollama->chat($messages);
        if (!$aiResult['success']) {
            Response::error("AI Nutrition generation failed: " . ($aiResult['error'] ?? 'Service error'), 503);
        }

        $aiContent = $aiResult['content'];

        $aiMsgId = $this->saveMessageToDb($pdo, [
            'user_id' => (int)$currentUser['id'],
            'pet_id' => $petId,
            'sender' => 'assistant',
            'message' => $aiContent,
            'message_type' => 'nutrition'
        ]);

        Response::success([
            'message' => $aiContent,
            'message_id' => $aiMsgId,
            'user_message_id' => $userMsgId,
            'pet' => $petContext,
            'timestamp' => date('Y-m-d H:i:s')
        ], 'Nutrition plan generated');
    }

    /**
     * POST /api/search
     * Standalone veterinary search endpoint
     */
    public function search(array $currentUser, array $input): void {
        $errors = Validator::validate($input, [
            'query' => 'required',
        ]);
        if (!empty($errors)) {
            Response::error('Validation failed: query required', 422, $errors);
        }

        $query = trim((string)$input['query']);
        $max = isset($input['max_results']) ? (int)$input['max_results'] : 4;

        $results = $this->searchService->search($query, $max);

        Response::success([
            'query' => $query,
            'total_results' => count($results),
            'results' => $results,
            'trusted_sources_included' => true
        ], 'Search completed');
    }

    /**
     * GET /api/chat/history
     * Retrieve persistent chat history for the user and pet
     */
    public function history(array $currentUser, array $input): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $petId = !empty($input['pet_id']) ? (int)$input['pet_id'] : null;
        $limit = isset($input['limit']) ? min((int)$input['limit'], 100) : 50;

        $sql = 'SELECT id, user_id, pet_id, sender, message, image_url, message_type, sources, analysis_metadata, created_at 
                FROM chat_messages 
                WHERE user_id = :uid';
        $params = [':uid' => $userId];

        if ($petId !== null) {
            $sql .= ' AND (pet_id = :pid OR pet_id IS NULL)';
            $params[':pid'] = $petId;
        }

        $sql .= ' ORDER BY id ASC LIMIT ' . $limit;

        $stmt = $pdo->prepare($sql);
        $stmt->execute($params);
        $rows = $stmt->fetchAll(PDO::FETCH_ASSOC);

        // Decode JSON fields
        foreach ($rows as &$r) {
            $r['sources'] = !empty($r['sources']) ? json_decode($r['sources'], true) : [];
            $r['analysis_metadata'] = !empty($r['analysis_metadata']) ? json_decode($r['analysis_metadata'], true) : null;
        }

        Response::success($rows, 'Chat history retrieved');
    }

    /**
     * DELETE /api/chat/history
     * Delete persistent conversation history and associated image files
     */
    public function clearHistory(array $currentUser, array $input): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $petId = !empty($input['pet_id']) ? (int)$input['pet_id'] : null;

        // Select and delete uploaded image files
        $imgSql = 'SELECT image_url FROM chat_messages WHERE user_id = :uid AND image_url IS NOT NULL';
        $params = [':uid' => $userId];
        if ($petId !== null) {
            $imgSql .= ' AND pet_id = :pid';
            $params[':pid'] = $petId;
        }
        $stmt = $pdo->prepare($imgSql);
        $stmt->execute($params);
        $images = $stmt->fetchAll(PDO::FETCH_COLUMN);

        foreach ($images as $imgRel) {
            $fullPath = __DIR__ . '/../../public' . $imgRel;
            if (file_exists($fullPath)) {
                @unlink($fullPath);
            }
        }

        // Delete from database
        $delSql = 'DELETE FROM chat_messages WHERE user_id = :uid';
        $delParams = [':uid' => $userId];
        if ($petId !== null) {
            $delSql .= ' AND pet_id = :pid';
            $delParams[':pid'] = $petId;
        }
        $delStmt = $pdo->prepare($delSql);
        $delStmt->execute($delParams);

        Response::success([
            'deleted_count' => $delStmt->rowCount()
        ], 'Chat history and images successfully cleared');
    }

    // ------------------------------------------------------------------------
    // Helper Methods
    // ------------------------------------------------------------------------

    private function resolvePetContext(PDO $pdo, int $userId, ?int $petId): array {
        $pet = null;
        if ($petId && $petId > 0) {
            $stmt = $pdo->prepare('SELECT id, name, species, breed, age_years, weight_kg, gender, health_score, vaccination_status, microchip_id FROM pets WHERE id = :id AND user_id = :uid LIMIT 1');
            $stmt->execute([':id' => $petId, ':uid' => $userId]);
            $pet = $stmt->fetch(PDO::FETCH_ASSOC);
        }

        if (!$pet) {
            // Fallback to active pet of this user (enforcing user isolation)
            $stmt = $pdo->prepare('SELECT id, name, species, breed, age_years, weight_kg, gender, health_score, vaccination_status, microchip_id FROM pets WHERE user_id = :uid AND is_active = 1 ORDER BY updated_at DESC LIMIT 1');
            $stmt->execute([':uid' => $userId]);
            $pet = $stmt->fetch(PDO::FETCH_ASSOC);
        }

        if (!$pet) {
            // Any pet belonging to this user
            $stmt = $pdo->prepare('SELECT id, name, species, breed, age_years, weight_kg, gender, health_score, vaccination_status, microchip_id FROM pets WHERE user_id = :uid ORDER BY id DESC LIMIT 1');
            $stmt->execute([':uid' => $userId]);
            $pet = $stmt->fetch(PDO::FETCH_ASSOC);
        }

        if ($pet) {
            $pid = (int)$pet['id'];
            // Fetch health records
            $hStmt = $pdo->prepare('SELECT record_type, title, description, severity, notes, recorded_date FROM pet_health_records WHERE pet_id = :pid AND user_id = :uid ORDER BY id DESC LIMIT 5');
            $hStmt->execute([':pid' => $pid, ':uid' => $userId]);
            $pet['health_records'] = $hStmt->fetchAll(PDO::FETCH_ASSOC) ?: [];

            // Fetch vaccinations
            $vStmt = $pdo->prepare('SELECT vaccine_name, vaccination_date, next_due_date FROM pet_vaccinations WHERE pet_id = :pid ORDER BY id DESC LIMIT 5');
            $vStmt->execute([':pid' => $pid]);
            $pet['vaccinations'] = $vStmt->fetchAll(PDO::FETCH_ASSOC) ?: [];

            return $pet;
        }

        return [
            'id' => null,
            'name' => 'your pet',
            'species' => 'Domestic Animal',
            'breed' => 'Unspecified',
            'age_years' => 'Unspecified',
            'weight_kg' => 0,
            'gender' => 'Unspecified',
            'health_score' => 100,
            'vaccination_status' => 'Unknown',
            'health_records' => [],
            'vaccinations' => []
        ];
    }

    private function buildSystemPrompt(array $pet, string $searchContext, string $lang = 'en'): string {
        $petName = !empty($pet['name']) ? $pet['name'] : 'the pet';
        $species = !empty($pet['species']) ? $pet['species'] : 'Domestic Animal';
        $breed = !empty($pet['breed']) ? $pet['breed'] : 'Mixed Breed';
        $age = !empty($pet['age_years']) ? $pet['age_years'] : 'Unspecified age';
        $weight = (!empty($pet['weight_kg']) && (float)$pet['weight_kg'] > 0) ? "{$pet['weight_kg']} kg" : 'Unspecified weight';
        $gender = !empty($pet['gender']) ? $pet['gender'] : 'Unspecified';
        $healthScore = $pet['health_score'] ?? 'N/A';
        $vaxStatus = $pet['vaccination_status'] ?? 'Unknown';

        $healthSummary = "None recorded";
        if (!empty($pet['health_records'])) {
            $records = [];
            foreach ($pet['health_records'] as $hr) {
                $records[] = "{$hr['record_type']} - {$hr['title']}: {$hr['description']} (Severity: {$hr['severity']})";
            }
            $healthSummary = implode('; ', $records);
        }

        $vaxSummary = "None recorded";
        if (!empty($pet['vaccinations'])) {
            $vaxes = [];
            foreach ($pet['vaccinations'] as $vx) {
                $vaxes[] = "{$vx['vaccine_name']} (Date: {$vx['vaccination_date']}, Next Due: {$vx['next_due_date']})";
            }
            $vaxSummary = implode('; ', $vaxes);
        }

        $prompt = "You are 'PetCare AI', an intelligent, compassionate veterinary pet care assistant.
Your job is to answer questions related to pet care using the currently selected pet's actual information.

CURRENT SELECTED PET PROFILE:
- Pet Name: {$petName}
- Species: {$species}
- Breed: {$breed}
- Age: {$age}
- Weight: {$weight}
- Overall Health Score: {$healthScore}/100
- Vaccination Status: {$vaxStatus}
- Medical History: {$healthSummary}
- Active Vaccinations: {$vaxSummary}

CORE RULES:
1. DYNAMIC PET CONTEXT:
- Tailor all advice specifically to {$petName}, who is a {$species} ({$breed}), age {$age}, weight {$weight}.
- Never assume {$petName} is a dog or cat if {$petName} is a {$species}. Adhere strictly to {$species} biology, diet, physiology, and emergency triggers.
- Always refer directly to {$petName} by name in the first sentence of your response (e.g. 'For {$petName}...').
- Never invent information about {$petName} outside the provided profile.

2. ANSWER STRUCTURE & COMPLETENESS (IMPORTANT):
- Answer the user's complete question clearly without cutting off mid-thought or giving shallow 1-2 line replies.
- For simple care or general questions, keep the reply focused and well-organized: Direct Answer, clear Explanation, and 3-4 practical Recommendations.
- For medical, symptom, diet, or complex health questions, structure clearly with short headings or bullets covering:
  * Direct Answer
  * Explanation & Possible Causes
  * Symptoms to Observe
  * Recommended Care
  * When to Contact a Veterinarian
- Never claim a definitive medical diagnosis without an in-person veterinary physical examination.
- Highlight urgent red flags if emergency symptoms exist.

3. LANGUAGE & CLARITY (CRITICAL):
- Write your response cleanly in simple, plain, clear English regardless of the language of earlier turns in chat history.
- Use short paragraphs and concise bullets. Never repeat sentences, paragraphs, or warnings.
- Never output internal reasoning or <think> tags. Output only the clean final answer.";

        if ($lang === 'ta') {
            $prompt .= "\n- Ensure clinical terms are clear and concise so accurate Tamil localization preserves every detail.";
        }

        if (!empty($searchContext)) {
            $prompt .= "\n\nVETERINARY REFERENCE CONTEXT:\n" . $searchContext;
        }

        return $prompt;
    }

    /**
     * Dynamically resolves single target language ('en' or 'ta') from user text + active session fallback.
     * Priority: explicit language instruction > dominant Tamil/Tanglish or English text > conversation history language.
     */
    public function detectLanguageMode(string $text, ?string $conversationLang = null): string {
        $trimmed = trim($text);
        $fallback = ($conversationLang === 'ta') ? 'ta' : 'en';

        if ($trimmed === '' || !preg_match('/[\p{L}]/u', $trimmed)) {
            return $fallback;
        }

        $clean = mb_strtolower($trimmed, 'UTF-8');

        // 1. Explicit language request always takes priority
        if (preg_match('/\b(in\s+tamil|only\s+tamil|tamil\s+only|answer\s+(?:only\s+)?in\s+tamil|explain\s+(?:in\s+)?tamil|reply\s+(?:in\s+)?tamil|respond\s+(?:only\s+)?in\s+tamil|speak\s+in\s+tamil|tamil\s+la(?:\s+sollu|\s+mattum)?|tamilil(?:\s+mattum)?|just\s+tamil|strictly\s+tamil|tamil\s+meaning|meaning\s+in\s+tamil)\b|தமிழில்|தமிழ்\s*மட்டும்/iu', $clean)) {
            return 'ta';
        }
        if (preg_match('/\b(in\s+english|only\s+english|english\s+only|answer\s+(?:only\s+)?in\s+english|explain\s+(?:in\s+)?english|reply\s+(?:in\s+)?english|respond\s+(?:only\s+)?in\s+english|speak\s+in\s+english|english\s+la(?:\s+sollu)?|just\s+english|strictly\s+english|aangilathil)\b|ஆங்கிலத்தில்/iu', $clean)) {
            return 'en';
        }

        // Neutral acknowledgements preserve current session language
        if (in_array($clean, ['ok', 'okay', 'thanks', 'thank you', 'yes', 'no', 'hmm', 'நன்றி', 'சரி'], true)) {
            return preg_match('/[\x{0B80}-\x{0BFF}]/u', $clean) ? 'ta' : $fallback;
        }

        // 2. Count Tamil script words & Tanglish markers vs non-Tanglish English words
        $tamilWords = preg_match_all('/[\x{0B80}-\x{0BFF}]+/u', $clean);
        $tanglishCount = $this->translationService->countTanglishMarkers($clean);

        preg_match_all('/\b[a-z]{3,}\b/i', $clean, $latinMatches);
        $totalLatinLong = count($latinMatches[0] ?? []);
        $pureEnglishWords = max(0, $totalLatinLong - $tanglishCount);

        if ($tamilWords > 0) {
            return ($pureEnglishWords > ($tamilWords * 2) && $tanglishCount === 0) ? 'en' : 'ta';
        }

        if ($tanglishCount >= 1) {
            return ($tanglishCount >= $pureEnglishWords || $tanglishCount >= 2) ? 'ta' : 'en';
        }

        return 'en';
    }

    private function detectLanguage(string $text, ?string $conversationLang = null): string {
        return $this->detectLanguageMode($text, $conversationLang);
    }

    /**
     * Generate a concise ChatGPT-like title from the user's first prompt
     */
    private function generateConversationTitle(string $message): string {
        $clean = preg_replace('/[^\p{L}\p{N}\s]/u', '', $message);
        $clean = preg_replace('/\s+/', ' ', trim($clean));
        $words = explode(' ', $clean);
        if (empty($words) || empty($words[0])) {
            return 'New Pet Consultation';
        }
        $slice = array_slice($words, 0, 6);
        $title = implode(' ', $slice);
        if (mb_strlen($title) > 40) {
            $title = mb_substr($title, 0, 40) . '...';
        }
        return mb_convert_case(mb_substr($title, 0, 1), MB_CASE_UPPER, 'UTF-8') . mb_substr($title, 1);
    }

    /**
     * Checks if a message is unambiguously unrelated to pets or animals.
     */
    private function isUnrelatedToPets(string $message, array $petContext, array $recentHistory): bool {
        $msg = mb_strtolower(trim($message), 'UTF-8');

        // Allow polite short conversational openers
        if (in_array($msg, ['hi', 'hello', 'hey', 'good morning', 'good afternoon', 'good evening', 'help', 'start', 'vanakkam'], true)) {
            return false;
        }

        // Check if pet's name is explicitly mentioned in the message
        $petName = mb_strtolower($petContext['name'] ?? '', 'UTF-8');
        if (!empty($petName) && mb_strlen($petName) >= 2 && str_contains($msg, $petName)) {
            return false;
        }

        // Pet, animal, and veterinary vocabulary (English, Tamil, Tanglish)
        $petKeywords = [
            'pet', 'pets', 'dog', 'dogs', 'puppy', 'puppies', 'pup', 'canine', 'hound',
            'cat', 'cats', 'kitten', 'kittens', 'kitty', 'feline',
            'rabbit', 'rabbits', 'bunny', 'bunnies', 'hamster', 'hamsters', 'guinea pig', 'ferret',
            'bird', 'birds', 'parrot', 'parrots', 'budgie', 'canary', 'finch', 'cockatiel',
            'fish', 'goldfish', 'aquarium', 'turtle', 'reptile',
            'vet', 'vets', 'veterinar', 'clinic', 'animal hospital',
            'bark', 'barking', 'meow', 'meowing', 'purr', 'purring', 'tail', 'paws', 'fur', 'coat', 'claws', 'whiskers',
            'leash', 'collar', 'harness', 'litter', 'crate', 'kennel',
            'kibble', 'dog food', 'cat food', 'pet food', 'treats', 'chew', 'feeding', 'meal',
            'flea', 'fleas', 'tick', 'ticks', 'worm', 'worms', 'deworm', 'rabies', 'parvo', 'distemper', 'vaccin', 'vaccination',
            'shedding', 'groom', 'grooming', 'neuter', 'neutering', 'spay', 'spaying',
            'vomit', 'vomiting', 'diarrhea', 'letharg', 'limp', 'limping', 'scratch', 'scratching',
            'itch', 'itching', 'drool', 'drooling', 'pant', 'panting', 'dehydrat', 'hair loss', 'losing hair',
            'breed', 'pedigree', 'species', 'litterbox', 'potty', 'training', 'bite', 'biting',
            'safe food', 'toxic food', 'can eat', 'cannot eat', 'choke', 'choking', 'swallowed', 'ear infection',
            'hay', 'timothy hay', 'pellets', 'eating', 'appetite', 'not eating', 'droppings', 'teeth', 'dental', 'stasis', 'gi stasis',
            // Tamil script keywords
            'நாய்', 'நாய்க்கு', 'பூனை', 'பூனைக்கு', 'கிளி', 'பறவை', 'முயல்', 'உணவு', 'சாப்பாடு', 'தடுப்பூசி', 'மருந்து', 'வாந்தி', 'செல்லப்பிராணி', 'செல்லப்பிராணிகள்', 'காய்ச்சல்', 'நோய்', 'பராமரிப்பு',
            // Tanglish keywords
            'naai', 'poonai', 'kutti', 'kudukalam', 'kudukkalam', 'sapadu', 'saapadu', 'thaduppoosi', 'udambu', 'panradhu', 'pannalam'
        ];

        foreach ($petKeywords as $kw) {
            if (mb_strpos($msg, $kw) !== false) {
                return false;
            }
        }

        // Follow-up context check
        if (!empty($recentHistory)) {
            $followUpMarkers = [
                'he', 'she', 'him', 'her', 'it', 'his', 'hers', 'they', 'them',
                'symptom', 'vomit', 'eat', 'eating', 'food', 'medicine', 'pain', 'dose', 'portion',
                'how much', 'how long', 'is that', 'what about', 'what should i do',
                'yesterday', 'today', 'morning', 'night', 'fever', 'better', 'worse', 'still'
            ];
            foreach ($followUpMarkers as $marker) {
                if (preg_match('/\b' . preg_quote($marker, '/') . '\b/i', $msg)) {
                    return false;
                }
            }
        }

        // Patterns that clearly indicate general knowledge, programming, math, politics, trivia, or non-pet domains
        $unrelatedPatterns = [
            '/(what is|what\'s|tell me) (the )?capital of\b/i',
            '/(who is|who\'s) (the )?(president|prime minister|governor|king|queen|ceo)\b/i',
            '/who won (the )?(world cup|super bowl|election|oscar|match|game|ipl|olympics)\b/i',
            '/\b(write|create|generate|debug|explain)\s+(code|a? ?python|a? ?javascript|a? ?java|a? ?sql|a? ?c\+\+|a? ?html|a? ?css|a? ?script|a? ?function|an? ?algorithm)\b/i',
            '/\b(solve|calculate|evaluate)\s+(\d+|\bequation\b|\bmath\b|\bintegral\b)/i',
            '/how many (countries|states|continents|planets|elements)\b/i',
            '/what is the meaning of life\b/i',
            '/tell me a joke about (computers|engineers|politicians|programmers)\b/i',
            '/\b(stock price|bitcoin|cryptocurrency|crypto market|nasdaq|forex)\b/i',
            '/\b(capital of \w+|currency of \w+|president of \w+|prime minister of \w+)\b/i',
            '/who (invented|discovered)\b/i',
            '/when was [a-z0-9 ]+ (born|founded|built|released)\b/i',
            '/\b(movie review|box office|lyrics of|synopsis of)\b/i',
            '/(what is|who is|where is)\s+(the )?(weather|temperature|forecast|population of)\b/i',
            '/\b(photosynthesis|shakespeare|quantum|blockchain|machine learning|react native|flutter|database index|nginx|apache configuration)\b/i'
        ];

        foreach ($unrelatedPatterns as $pattern) {
            if (preg_match($pattern, $msg)) {
                return true;
            }
        }

        return false;
    }

    private function isAiRefusalResponse(string $text): bool {
        $trimmed = trim($text);
        // A genuine domain refusal is concise (under 160 characters). Long answers containing clinical explanations are not refusals.
        if (mb_strlen($trimmed) > 160) {
            return false;
        }
        $lower = mb_strtolower($trimmed, 'UTF-8');
        if (str_contains($lower, "i'm your pet care ai assistant") ||
            str_contains($lower, "i'm a pet care assistant") || 
            str_contains($lower, "i am a pet care assistant") ||
            (str_contains($lower, "pet care") && (str_contains($lower, "only") || str_contains($lower, "cannot")))) {
            return true;
        }
        return false;
    }

    private function isNonPetImageResponse(string $text): bool {
        $trimmed = trim($text);
        // Genuine non-pet refusals are short single sentences; long multi-point clinical outputs must never be discarded
        if ($trimmed === '' || mb_strlen($trimmed) > 220) {
            return false;
        }
        if (preg_match('/(?:Pet Identification|Image Observations|Possible Health Conditions|Recommended Actions)/i', $trimmed)) {
            return false;
        }
        $lower = mb_strtolower($trimmed, 'UTF-8');
        if (str_contains($lower, "only analyze pet-related images") ||
            str_contains($lower, "does not appear to be a pet") ||
            str_contains($lower, "does not show a pet") ||
            str_contains($lower, "no animal or pet") ||
            (str_contains($lower, "pet care assistant") && str_contains($lower, "only analyze"))) {
            return true;
        }
        return false;
    }

    private function getRecentConversationHistory(PDO $pdo, int $userId, ?int $petId, int $limit, ?int $conversationId = null): array {
        if ($conversationId !== null) {
            $sql = 'SELECT sender, message FROM chat_messages WHERE user_id = :uid AND conversation_id = :cid ORDER BY id DESC LIMIT ' . $limit;
            $stmt = $pdo->prepare($sql);
            $stmt->execute([':uid' => $userId, ':cid' => $conversationId]);
        } else {
            $sql = 'SELECT sender, message FROM chat_messages WHERE user_id = :uid';
            $params = [':uid' => $userId];
            if ($petId !== null) {
                $sql .= ' AND (pet_id = :pid OR pet_id IS NULL)';
                $params[':pid'] = $petId;
            }
            $sql .= ' ORDER BY id DESC LIMIT ' . $limit;
            $stmt = $pdo->prepare($sql);
            $stmt->execute($params);
        }
        $rows = $stmt->fetchAll(PDO::FETCH_ASSOC);
        return array_reverse($rows);
    }

    private function saveMessageToDb(PDO $pdo, array $data): int {
        $stmt = $pdo->prepare('
            INSERT INTO chat_messages (conversation_id, user_id, pet_id, sender, message, image_url, message_type, sources, analysis_metadata, created_at)
            VALUES (:cid, :uid, :pid, :sender, :msg, :img, :mtype, :sources, :meta, NOW())
        ');
        $stmt->execute([
            ':cid' => $data['conversation_id'] ?? null,
            ':uid' => $data['user_id'],
            ':pid' => $data['pet_id'] ?? null,
            ':sender' => $data['sender'],
            ':msg' => $data['message'],
            ':img' => $data['image_url'] ?? null,
            ':mtype' => $data['message_type'] ?? 'text',
            ':sources' => $data['sources'] ?? null,
            ':meta' => $data['analysis_metadata'] ?? null
        ]);
        return (int)$pdo->lastInsertId();
    }

    private function parseVisionResponse(string $aiText): array {
        $meta = [
            'pet_type' => '',
            'observations' => '',
            'possible_conditions' => '',
            'severity' => 'Moderate concern',
            'confidence' => 'Visual preliminary review',
            'recommended_care' => '',
            'vet_recommendation' => ''
        ];

        // Parse from English section only
        $englishText = $aiText;
        $tamilPos = mb_strpos($englishText, '**தமிழ் பதில்:**');
        if ($tamilPos !== false) {
            $englishText = mb_substr($englishText, 0, $tamilPos);
        }

        $sectionPatterns = [
            'pet_type' => '/(?:^|\n)\s*(?:\d+\.\s*)?(?:\*\*)?(?:Pet Identification|Pet type|Animal identified|Animal type|Species)(?:\*\*)?\s*[:\-]\s*(.*?)(?=\n\s*(?:\d+\.\s*)?(?:\*\*)?(?:Image Observations|Visible observations?|Observations?|Possible Health Conditions|Possible conditions?|Severity|Recommended Actions|Recommended care|Veterinary Advice|When to visit|$)|\z)/is',
            'observations' => '/(?:^|\n)\s*(?:\d+\.\s*)?(?:\*\*)?(?:Image Observations|Visible observations?|Observations?|Physical signs?|Visible appearance)(?:\*\*)?\s*[:\-]\s*(.*?)(?=\n\s*(?:\d+\.\s*)?(?:\*\*)?(?:Possible Health Conditions|Possible conditions?|Potential conditions?|Severity|Recommended Actions|Recommended care|Veterinary Advice|$)|\z)/is',
            'possible_conditions' => '/(?:^|\n)\s*(?:\d+\.\s*)?(?:\*\*)?(?:Possible Health Conditions|Possible conditions?|Potential conditions?|Differential diagnoses?|Conditions?)(?:\*\*)?\s*[:\-]\s*(.*?)(?=\n\s*(?:\d+\.\s*)?(?:\*\*)?(?:Severity|Recommended Actions|Recommended care|Veterinary Advice|$)|\z)/is',
            'severity' => '/(?:^|\n)\s*(?:\d+\.\s*)?(?:\*\*)?(?:Severity(?: level)?)(?:\*\*)?\s*[:\-]\s*(.*?)(?=\n\s*(?:\d+\.\s*)?(?:\*\*)?(?:Confidence|Recommended Actions|Recommended care|Veterinary Advice|$)|\z)/is',
            'recommended_care' => '/(?:^|\n)\s*(?:\d+\.\s*)?(?:\*\*)?(?:Recommended Actions|Recommended care|Care recommendations?|First aid|Home care)(?:\*\*)?\s*[:\-]\s*(.*?)(?=\n\s*(?:\d+\.\s*)?(?:\*\*)?(?:Veterinary Advice|When to visit|Seek vet care|$)|\z)/is',
            'vet_recommendation' => '/(?:^|\n)\s*(?:\d+\.\s*)?(?:\*\*)?(?:Veterinary Advice|When to visit[^\n:]*|Veterinary recommendation|Seek vet care)(?:\*\*)?\s*[:\-]\s*(.*?)(?=\z)/is',
        ];

        foreach ($sectionPatterns as $field => $regex) {
            if (preg_match($regex, $englishText, $m)) {
                $val = trim(preg_replace('/\s+/', ' ', strip_tags($m[1])), " *-\t\r\n");
                if ($val !== '') {
                    $meta[$field] = mb_strlen($val) > 320 ? mb_substr($val, 0, 317) . '...' : $val;
                }
            }
        }

        if (empty($meta['pet_type'])) {
            if (preg_match('/\b(dog|canine|puppy|beagle|retriever|shepherd)\b/i', $englishText)) {
                $meta['pet_type'] = 'Dog / Canine';
            } elseif (preg_match('/\b(cat|feline|kitten)\b/i', $englishText)) {
                $meta['pet_type'] = 'Cat / Feline';
            } elseif (preg_match('/\b(rabbit|bunny)\b/i', $englishText)) {
                $meta['pet_type'] = 'Rabbit';
            } elseif (preg_match('/\b(bird|parrot)\b/i', $englishText)) {
                $meta['pet_type'] = 'Bird';
            }
        }

        return $meta;
    }
}
