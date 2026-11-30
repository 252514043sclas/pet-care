<?php
require_once __DIR__ . '/../src/Services/OllamaService.php';
require_once __DIR__ . '/../src/Services/TranslationService.php';

use App\Services\OllamaService;
use App\Services\TranslationService;

$ollama = new OllamaService();
$translator = new TranslationService();

echo "========================================================\n";
echo "   TESTING BILINGUAL PIPELINE (ENGLISH + ACCURATE TAMIL)\n";
echo "========================================================\n\n";

$pet = [
    'name' => 'shero',
    'species' => 'Dog',
    'breed' => 'Shih Tzu',
    'age_years' => '1 year',
    'weight_kg' => 5.0,
    'health_score' => 95,
    'vaccination_status' => 'Up to date'
];

$userQuestion = "What food should I give my pet?";
echo "User Question: {$userQuestion}\n";
echo "Pet: {$pet['name']} ({$pet['species']} - {$pet['breed']}, {$pet['age_years']}, {$pet['weight_kg']} kg)\n\n";

$systemPrompt = "You are 'PetCare AI', an intelligent veterinary assistant.
Your job is to answer pet care questions for the currently selected pet:
- Pet Name: {$pet['name']}
- Species: {$pet['species']}
- Breed: {$pet['breed']}
- Age: {$pet['age_years']}
- Weight: {$pet['weight_kg']} kg

INSTRUCTIONS:
1. Provide a direct, helpful answer in simple, understandable English tailored to {$pet['name']}.
2. Mention {$pet['name']} by name in the first sentence.
3. Explain reasons clearly and give 3-4 safe, actionable feeding recommendations.
4. Mention any foods to avoid for dogs (e.g. chocolate, onions, grapes).
5. State when to consult a veterinarian.
6. Do NOT output Tamil or other languages. Output exclusively in simple English.";

$messages = [
    ['role' => 'system', 'content' => $systemPrompt],
    ['role' => 'user', 'content' => $userQuestion]
];

$t0 = microtime(true);
$aiRes = $ollama->chat($messages, [
    'num_predict' => 500,
    'temperature' => 0.3,
    'repeat_penalty' => 1.25,
    'repeat_last_n' => 128
]);
$elapsed = round(microtime(true) - $t0, 2);

echo "Ollama Generation Finished in {$elapsed}s. Success: " . ($aiRes['success'] ? 'YES' : 'NO') . "\n";
$englishAnswer = trim($aiRes['content']);
echo "English Answer:\n{$englishAnswer}\n\n";

$t1 = microtime(true);
$tamilAnswer = $translator->englishToTamil($englishAnswer);
$transElapsed = round(microtime(true) - $t1, 2);
echo "Tamil Translation Finished in {$transElapsed}s.\n";
echo "Tamil Answer:\n{$tamilAnswer}\n\n";

$bilingual = "**English Answer:**\n" . $englishAnswer . "\n\n**தமிழ் பதில்:**\n" . $tamilAnswer;
$deduped = OllamaService::deduplicateResponse($bilingual);

echo "---------------- FINAL RESPONSE ----------------\n";
echo $deduped . "\n";
echo "------------------------------------------------\n";
