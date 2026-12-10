---
title: CSS & JSON
description: "vscode-langservers-extracted से CSS और JSON लैंग्वेज सर्वर, जो HTML सर्वर के साथ इंस्टॉल होते हैं।"
source: 51881141a9f8
---

CSS और JSON फ़ाइलों को कोड इंटेलिजेंस CSS और JSON लैंग्वेज
सर्वर से मिलता है। HTML, उसका लैंग्वेज सर्वर और उसका लाइव पूर्वावलोकन
[HTML](/docs/html) पेज पर हैं।

## लैंग्वेज सर्वर

CSS और JSON फ़ाइलें **vscode-css-language-server** और
**vscode-json-language-server** इस्तेमाल करती हैं। ये VS Code से निकाले गए उन सर्वरों में से दो हैं जो HTML सर्वर के साथ
npm पैकेज **vscode-langservers-extracted** में एक साथ प्रकाशित होते हैं।
ये Node.js प्रोग्राम हैं, इसलिए इन्हें **Node.js** चाहिए। अगर लैंग्वेज सर्वर बंद हैं, तो किसी विंडो में खुलने वाली पहली CSS फ़ाइल
पूछती है **CSS कोड इंटेलिजेंस चालू करें?**, **चालू करें** और **अभी नहीं** के साथ, ठीक
[Python वाले प्रस्ताव](/docs/python#language-server) की तरह।

एक इंस्टॉल से CSS, JSON और HTML तीनों सर्वर मिल जाते हैं। बैनर पर **इंस्टॉल करें**,
सेटिंग्स → LSP में CSS, JSON या HTML कार्ड पर **इंस्टॉल करें…**, निदान का
**इंस्टॉल करें…** या **इंस्टॉल: लैंग्वेज सर्वर…** vscode-langservers-extracted
**4.10.0** को Editora के अपने फ़ोल्डर में रखता है; यह कहाँ जाता है, कौन-सा npm और Node.js
इस्तेमाल करता है, और पुरानी कॉपी कैसे अपडेट होती है, यह HTML पेज पर
[इसे इंस्टॉल करना](/docs/html-language-server#installing-it) में है। CSS और JSON
सर्वर उसी Node.js पर चलते हैं जिस पर HTML सर्वर चलता है: **सेटिंग्स → बिल्ड टूल** के नीचे
**Node.js** कार्ड पर चुना गया, वरना आपके `PATH` पर मौजूद `node`,
किसी प्रोजेक्ट का `.nvmrc` कभी नहीं।

CSS सर्वर हर रंग से पहले एक छोटा स्वॉच बनाता है। कोई दूसरा रंग चुनने के लिए स्वॉच पर क्लिक करें, या
कर्सर को रंग पर रखकर **LSP: रंग चुनें…** चलाएँ; HTML पेज पर
[कलर पिकर](/docs/html-language-server#colour-picker) देखें।

**टिप्पणियों वाला JSON।** इन फ़ाइलों में टिप्पणियाँ और अंत में कॉमा चल जाते हैं:
`tsconfig.json` और `jsconfig.json` (और उनके `tsconfig.*.json` रूप),
`.eslintrc`, `.eslintrc.json`, `.babelrc`, `.babelrc.json`, `.swcrc`,
`deno.json`, `bun.lock`, किसी `.vscode` फ़ोल्डर में कोई भी `.json` फ़ाइल, और `*.jsonc`
और `*.code-workspace` फ़ाइलें। बाकी `.json` फ़ाइलें सख्त JSON हैं।

**package.json और tsconfig.json** Editora के साथ आने वाले स्कीमा से जाँचे और
पूरे किए जाते हैं, इसलिए ये ऑफ़लाइन भी काम करते हैं। JSON सर्वर गलत वर्तनी वाले
कंपाइलर विकल्प जैसे `"strictt"`, गलत वैल्यू जैसे `"type": "modul"`,
या ऐसे `"scripts"` को चिह्नित करता है जो ऑब्जेक्ट नहीं है, और `compilerOptions` के अंदर की कुंजियों और
वैल्यू को पूरा करता है और समझाता है। tsconfig स्कीमा `tsconfig.json`,
`tsconfig.*.json`, `tsconfig-*.json`, `jsconfig.json` और `jsconfig.*.json` को कवर करता है।
`package.json` में अनजान शीर्ष-स्तरीय कुंजियाँ चल जाती हैं, क्योंकि टूल अपनी कुंजियाँ जोड़ते हैं।

![एडिटर में widget.css और संरचना पैनल, जो उसके नियम उनकी पंक्तियों के साथ दिखाता है: :root, body, .widget, .count, .count.negative और .buttons button](/screenshots/docs/lang-css.png "संरचना पैनल में किसी स्टाइलशीट के नियम।")
