---
title: PowerShell
description: "PowerShell Editor Services से PowerShell का कोड इंटेलिजेंस और डीबगिंग।"
source: b8df88f76b2a
---

PowerShell को कोड इंटेलिजेंस और डीबगिंग PowerShell Editor Services
(PSES) से मिलते हैं, जो VS Code के PowerShell एक्सटेंशन का इंजन है और `pwsh`
(PowerShell 7) पर चलता है। Editora इनमें से कोई भी इंस्टॉल नहीं करता; देखें
[PSES इंस्टॉल करना](#installing-pses)।

![एडिटर में shelf.ps1, उसके param ब्लॉक और आइटम की सूची के साथ, और Invoke-Checkout, ConvertTo-Quantity और Invoke-Restock फ़ंक्शन दिखाती संरचना टूल विंडो](/screenshots/docs/lang-powershell.png "एक PowerShell स्क्रिप्ट और संरचना टूल विंडो में उसकी रूपरेखा।")

## लैंग्वेज सर्वर

<a id="code-intelligence"></a>PSES PowerShell का [लैंग्वेज सर्वर](/docs/lsp) है: PSScriptAnalyzer से
डायग्नोस्टिक्स (स्क्रिप्ट में कोई alias, कोई अप्रयुक्त वेरिएबल), कम्प्लीशन,
होवर, परिभाषा पर जाएँ, रेफ़रेंस, नाम बदलना, फ़ॉर्मेटिंग, डॉक्यूमेंट सिंबल और
फ़ोल्डिंग। **सेटिंग्स → LSP** में खाली **PowerShell सर्वर कमांड** PSES को वहीं से
शुरू करता है जहाँ डीबगर उसे पाता है, `pwsh` पर; उसे किसी और तरह शुरू करने के लिए
अपनी कमांड सेट करें।

## चलाना

किसी `.ps1` स्क्रिप्ट की पहली पंक्ति पर ▶ होता है। **फ़ाइल चलाएँ** (`file.run`: `C-c r`
Emacs कीमैप में, VS Code में Ctrl+Shift+B (macOS पर ⌘⇧B)) उसे
`pwsh -NoLogo -NoProfile -File` से उसके फ़ोल्डर में चलाता है, उन आर्गुमेंट के साथ जो
**फ़ाइल: आर्गुमेंट के साथ चलाएँ…** से सेट किए गए हैं। Windows पर `pwsh` न हो तो Windows PowerShell का
`powershell` उसे चलाता है। मॉड्यूल (`.psm1`) या डेटा फ़ाइल (`.psd1`) पर ▶ नहीं होता।

## डीबग करना

किसी `.ps1` पर **डीबग: शुरू करें / जारी रखें** (`debug.start`: Emacs कीमैप में `C-c C-d d`,
VS Code, CUA और Sublime Text कीमैप में F5, IntelliJ IDEA कीमैप में Shift+F9 (macOS पर ⌃D)) उसे PSES पर डीबग करता है,
उसके फ़ोल्डर में, उसके आर्गुमेंट के साथ:

- **ब्रेकपॉइंट**, कंडीशन, हिट काउंट और लॉग संदेश के साथ, और किसी कमांड के नाम से
  **फ़ंक्शन ब्रेकपॉइंट**।
- **स्टेपिंग**, **कॉल स्टैक**, और PowerShell के स्कोप में **वेरिएबल**:
  Auto, Local, Script और Global। **मान सेट करें** किसी वेरिएबल को बदलता है।
- **डीबग कंसोल** रुके हुए फ़्रेम में किसी एक्सप्रेशन का मूल्यांकन करता है।
- **स्क्रिप्ट का आउटपुट** चलते समय ही डीबग कंसोल में आता है: उसका आउटपुट,
  `Write-Host`, चेतावनियाँ (`WARNING:`), verbose और debug संदेश, और त्रुटियाँ,
  उसी तरह फ़ॉर्मेट होकर जैसे PowerShell का अपना कंसोल उन्हें फ़ॉर्मेट करता है।

`request: launch` वाला `PowerShell` टाइप का **launch.json** कॉन्फ़िगरेशन
अपना `script`, कोई फ़ाइल या कमांड, अपने `args` और `cwd` के साथ उसी
तरह चलाता है। चल रहे PowerShell से अटैच करना समर्थित नहीं है।

डीबग सत्र में PSES का अपना कोई कंसोल नहीं होता (उसके कंसोल को असली
टर्मिनल चाहिए), इसलिए स्क्रिप्ट लपेटकर चलती है: उसकी स्ट्रीम मिलाकर
PSES के स्टैंडर्ड एरर में लिखी जाती हैं, जिसे डीबग कंसोल दिखाता है। जो स्क्रिप्ट
`Read-Host` से इनपुट पढ़ती है, उसे कोई इनपुट नहीं मिलता।

## PSES इंस्टॉल करना

[PowerShell](https://learn.microsoft.com/powershell/scripting/install/installing-powershell) इंस्टॉल करें,
और या तो VS Code का PowerShell एक्सटेंशन या
[github.com/PowerShell/PowerShellEditorServices](https://github.com/PowerShell/PowerShellEditorServices/releases) से PSES का रिलीज़ zip।
Editora PSES की `Start-EditorServices.ps1` ढूँढता है:

- **सेटिंग्स → डीबगिंग → PowerShell** में सेट किए गए पाथ पर: स्क्रिप्ट, या
  वह फ़ोल्डर जिसमें आपने रिलीज़ अनपैक की;
- वरना Editora के अपने फ़ोल्डर में, उसके सेटिंग्स फ़ोल्डर (`~/.editora`) के अंदर `plugins/dap/powershell`:
  रिलीज़ वहाँ अनपैक करें और कुछ भी सेट करने की ज़रूरत नहीं;
- वरना VS Code के PowerShell एक्सटेंशन (`ms-vscode.powershell`) में, सबसे नया।

**सेटिंग्स → डीबगिंग** का **PowerShell** कार्ड बताता है कि वह मिला या नहीं,
और **निदान** में उसकी एक पंक्ति है।
