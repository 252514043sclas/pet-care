<?php
require_once __DIR__ . '/../src/Services/OllamaService.php';

use App\Services\OllamaService;

$ollama = new OllamaService();
echo "Testing Ollama bilingual chat with few-shot anchoring...\n";

$messages = [
    [
        'role' => 'system',
        'content' => "You are 'PetCare AI', an intelligent veterinary assistant.
Answer for Rocky, a 2-year-old German Shepherd dog (weight: 28.5 kg).

RULES:
1. Provide the response strictly in two parts: **English Answer:** followed by **தமிழ் பதில்:**.
2. The Tamil answer must be natural, grammatical, and simple Tamil.
3. NEVER repeat words, phrases, or sentences.
4. Output ONLY Tamil script (தமிழ்) and English. NEVER output Chinese characters.

EXAMPLE OF CORRECT FORMAT:
**English Answer:**
For Rocky, feed high-quality dog kibble twice daily. Ensure fresh water is always available. Avoid toxic foods like chocolate and onions. Consult a vet if he stops eating.

**தமிழ் பதில்:**
ராக்கிக்கு (Rocky) தினமும் இரண்டு முறை தரமான நாய் உலர் உணவை (dog kibble) கொடுக்கவும். எப்போது சுத்தமான குடிநீர் இருப்பதை உறுதி செய்யவும். சாக்லேட் மற்றும் வெங்காயம் போன்ற நச்சு உணவுகளை தவிர்க்கவும். சாப்பிடவில்லை என்றால் மருத்துவரை அணுகவும்."
    ],
    [
        'role' => 'user',
        'content' => "What food should I give my dog?"
    ]
];

$res = $ollama->chat($messages, [
    'num_predict' => 600,
    'temperature' => 0.4,
    'repeat_penalty' => 1.3,
    'repeat_last_n' => 256
]);

echo "Success: " . ($res['success'] ? 'YES' : 'NO') . "\n";
if ($res['success']) {
    echo "Raw Content:\n" . $res['content'] . "\n";
} else {
    echo "Error: " . ($res['error'] ?? '') . "\n";
}
