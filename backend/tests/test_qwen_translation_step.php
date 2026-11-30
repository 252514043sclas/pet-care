<?php
require_once __DIR__ . '/../src/Services/OllamaService.php';

use App\Services\OllamaService;

$ollama = new OllamaService();

$englishAnswer = "For Shero (a 1-year-old Shih Tzu weighing 5 kg), feed high-quality small-breed dog kibble twice daily. Ensure fresh, clean drinking water is always available. Avoid toxic foods like chocolate, onions, and grapes. If Shero shows loss of appetite or vomiting for more than 24 hours, take her to a veterinarian.";

echo "English Source:\n{$englishAnswer}\n\n";

$translationPrompt = "You are a professional veterinary translator. Translate the following English pet care advice into natural, clear, grammatically correct Tamil (தமிழ்).

RULES:
1. Write ONLY in natural Tamil script (தமிழ்).
2. Do NOT write in English or Chinese.
3. Do NOT repeat words or sentences.
4. Use standard pet care terms:
   - Dog = நாய்
   - Food = உணவு
   - Water = தண்ணீர்
   - Veterinarian/Doctor = கால்நடை மருத்துவர்
   - Toxic = நச்சுத்தன்மை வாய்ந்தது

English text to translate:
\"{$englishAnswer}\"

Tamil translation:";

$messages = [
    ['role' => 'user', 'content' => $translationPrompt]
];

$res = $ollama->chat($messages, [
    'num_predict' => 400,
    'temperature' => 0.3,
    'repeat_penalty' => 1.25,
    'repeat_last_n' => 128
]);

echo "Success: " . ($res['success'] ? 'YES' : 'NO') . "\n";
echo "Tamil Output:\n" . ($res['content'] ?? '') . "\n";
echo "Elapsed: " . ($res['elapsed'] ?? 0) . "s\n";
