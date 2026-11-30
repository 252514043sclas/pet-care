<?php
$text = "For Shero (Shih Tzu dog, 1 year old, 5 kg): Feed high-quality small dog food twice daily. Ensure fresh water is always available. Avoid chocolate and onions. If Shero is vomiting or not eating for 24 hours, take her to a veterinarian.";

$url = 'https://translate.googleapis.com/translate_a/single?client=gtx&sl=en&tl=ta&dt=t&q=' . urlencode($text);

$ch = curl_init($url);
curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
curl_setopt($ch, CURLOPT_FOLLOWLOCATION, true);
curl_setopt($ch, CURLOPT_TIMEOUT, 10);
curl_setopt($ch, CURLOPT_HTTPHEADER, [
    'User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36',
    'Accept: */*',
    'Accept-Language: en-US,en;q=0.9',
    'Referer: https://translate.google.com/'
]);

$res = curl_exec($ch);
$code = curl_getinfo($ch, CURLINFO_HTTP_CODE);
curl_close($ch);

echo "HTTP Code: {$code}\n";
if ($code === 200 && !empty($res)) {
    $json = json_decode($res, true);
    if (is_array($json) && !empty($json[0])) {
        $trans = '';
        foreach ($json[0] as $seg) {
            $trans .= $seg[0];
        }
        echo "Translation:\n{$trans}\n";
    } else {
        echo "Raw: " . substr($res, 0, 200) . "\n";
    }
} else {
    echo "Raw: " . substr($res, 0, 200) . "\n";
}
