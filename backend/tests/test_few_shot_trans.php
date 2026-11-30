<?php
require_once __DIR__ . '/../src/Services/OllamaService.php';

use App\Services\OllamaService;

$ollama = new OllamaService();

$text = "For Shero (Shih Tzu dog, 1 year old, 5 kg): Feed high-quality small dog food twice daily. Ensure fresh water is always available. Avoid chocolate and onions. If Shero is vomiting or not eating for 24 hours, take her to a veterinarian.";

$prompt = "Translate English pet care advice into fluent, natural Tamil sentences (தமிழ்).

Example 1:
English: Feed your dog twice daily and provide clean water.
Tamil: உங்கள் நாய்க்கு தினமும் இரண்டு முறை உணவளித்து, சுத்தமான குடிநீர் வழங்கவும்.

Example 2:
English: If your cat is vomiting or not eating, contact a veterinarian immediately.
Tamil: உங்கள் பூனை வாந்தி எடுத்தாலோ அல்லது சாப்பிடவில்லை என்றாலோ, உடனடியாக கால்நடை மருத்துவரை அணுகவும்.

Example 3:
English: Avoid chocolate and onions as they are poisonous to pets.
Tamil: சாக்லேட் மற்றும் வெங்காயம் செல்லப்பிராணிகளுக்கு நச்சுத்தன்மை வாய்ந்தவை என்பதால் அவற்றை தவிர்க்கவும்.

Now translate this text into Tamil:
English: {$text}
Tamil:";

$messages = [
    ['role' => 'user', 'content' => $prompt]
];

$res = $ollama->chat($messages, [
    'num_predict' => 300,
    'temperature' => 0.2,
    'repeat_penalty' => 1.25,
    'repeat_last_n' => 128
]);

echo "Success: " . ($res['success'] ? 'YES' : 'NO') . "\n";
echo "Tamil Output:\n" . ($res['content'] ?? '') . "\n";
