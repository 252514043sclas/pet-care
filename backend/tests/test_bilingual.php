<?php
require_once __DIR__ . '/../src/Services/OllamaService.php';

use App\Services\OllamaService;

$ollama = new OllamaService();
echo "Testing Ollama bilingual chat...\n";

$messages = [
    [
        'role' => 'system',
        'content' => "You are 'PetCare AI'. Answer for Rocky, a 2-year-old German Shepherd dog (28.5 kg).
You MUST provide your response strictly in the following two sections:

**English Answer:**
Provide a clear, complete, helpful answer in simple, understandable English tailored to Rocky.

**தமிழ் பதில்:**
Provide the accurate Tamil translation of the above English answer using natural, grammatically correct Tamil sentences.

STRICT ANTI-REPETITION RULES:
- Output the English section ONCE and the Tamil section ONCE.
- NEVER repeat sentences, paragraphs, or bullet points.
- NEVER loop Tamil text.
- Provide a complete answer without truncation."
    ],
    [
        'role' => 'user',
        'content' => "What food should I feed my dog?"
    ]
];

$res = $ollama->chat($messages, [
    'num_predict' => 1000,
    'temperature' => 0.3,
    'repeat_penalty' => 1.25,
    'repeat_last_n' => 128
]);

echo "Success: " . ($res['success'] ? 'YES' : 'NO') . "\n";
if (!$res['success']) {
    echo "Error: " . ($res['error'] ?? 'Unknown') . "\n";
} else {
    echo "Content:\n" . $res['content'] . "\n";
    echo "Elapsed: " . $res['elapsed'] . "s\n";
}
