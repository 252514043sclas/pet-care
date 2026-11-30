<?php
require_once __DIR__ . '/../src/Services/TranslationService.php';

use App\Services\TranslationService;

$t = new TranslationService();
$text = "For Shero (Shih Tzu, 1 yr, 5 kg):
1. Feed high-quality small breed dog kibble twice daily.
2. Provide clean fresh water at all times.
3. Avoid chocolate, onions, and grapes as they are toxic.
4. Contact a veterinarian if Shero vomits or stops eating.";

$tamil = $t->englishToTamil($text);
echo "TRANSLATED TAMIL:\n" . $tamil . "\n";
