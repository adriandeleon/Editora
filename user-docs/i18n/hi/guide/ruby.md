---
title: Ruby
description: "Ruby फ़ाइलें, RSpec, Minitest और Rails चलाना, और Ruby डीबग करना।"
source: 00a556192a3c
---

Ruby को कोड इंटेलिजेंस `ruby-lsp` से मिलता है, वह गटर से स्क्रिप्ट, टेस्ट और वेब ऐप
चलाता है, और rdbg से डीबग करता है।

## लैंग्वेज सर्वर

Ruby का लैंग्वेज सर्वर `ruby-lsp` है। Editora उसे PATH पर ढूँढता है या आपके लिए
इंस्टॉल करता है; [लैंग्वेज सर्वर](/docs/lsp#servers-are-auto-detected-never-bundled) देखें।

यह सिर्फ़ [विश्वसनीय फ़ोल्डर](/docs/trusted-folders) में शुरू होता है: यह फ़ोल्डर के
हर Ruby LSP add-on (`ruby_lsp/**/addon.rb`) को लोड करता है और प्रोजेक्ट की `Gemfile` पर
Bundler चलाता है, दोनों फ़ोल्डर का ही कोड हैं। जिस फ़ोल्डर पर आपने भरोसा नहीं किया है,
उसकी Ruby फ़ाइल यह बताती है, **फ़ोल्डर पर भरोसा करें** के साथ।

## चलाना

<a id="running-ruby-files"></a>किसी Ruby फ़ाइल पर *फ़ाइल चलाएँ* (`file.run`: Emacs कीमैप में `C-c r`, VS Code में Ctrl+Shift+B (macOS पर ⌘⇧B)) वही चलाता है जो वह फ़ाइल है, प्रोजेक्ट के फ़ोल्डर में (`Gemfile` वाला
सबसे नज़दीकी फ़ोल्डर) और bundle इंस्टॉल होने के बाद `bundle exec` के तहत:

- **RSpec** फ़ाइल (`…_spec.rb`) उस पर `rspec` चलाती है;
- **Minitest** फ़ाइल (`…_test.rb`, `test_….rb`) Rails ऐप में उस पर `bin/rails test`
  चलाती है, वरना उस पर `ruby -Itest`;
- किसी **Rails** ऐप की `config.ru` या `bin/rails` ऐप का डेवलपमेंट
  सर्वर, `bin/rails server`, 3000 से शुरू होकर पहले खाली पोर्ट पर शुरू करती है;
- कोई दूसरा **Rack** ऐप (Sinatra, Roda, कोई साधारण Rack ऐप: प्रोजेक्ट के फ़ोल्डर में
  `config.ru`) अपना सर्वर, `rackup`, 9292 से शुरू होकर पहले खाली पोर्ट पर
  शुरू करता है, अपनी `config.ru` से, प्रोजेक्ट के शीर्ष पर किसी Ruby फ़ाइल से (जैसे
  Sinatra की `app.rb`), या `app/` या `config/` के अंदर की किसी फ़ाइल से;
- अपने खुद के कोड वाली कोई भी दूसरी फ़ाइल `ruby file` के रूप में चलती है। जिस फ़ाइल में सिर्फ़ क्लास,
  मॉड्यूल और मेथड हों, उस पर ▶ नहीं होता।

सर्वर `127.0.0.1` पर सुनता है, और स्टेटस बार उसका पता बताता है, जैसे
*http://127.0.0.1:3000 परोसा जा रहा है*।

**फ़ाइल डीबग करें** यही काम डीबगर के तहत करता है (देखें
[Ruby डीबग करना](#debugging))। Rails ऐप के `app/` या `config/` के अंदर की किसी भी फ़ाइल में,
जैसे कोई controller, या Rack ऐप की `app.rb` में दबाने पर, डीबग
ऐप परोसता है।

![एडिटर में Ruby सैंपल की shelf.rb, पंक्ति 1 पर रन मार्कर, उसके checkout और parse_quantity मेथड दिखाती संरचना टूल विंडो, और नीचे स्क्रिप्ट के आउटपुट और Process finished with exit code 0 के साथ चलाएँ टूल विंडो](/screenshots/docs/lang-ruby.png "किसी Ruby स्क्रिप्ट पर फ़ाइल चलाएँ: आउटपुट चलाएँ टूल विंडो में जाता है।")

## टेस्ट

RSpec या Minitest फ़ाइल में **कर्सर वाला टेस्ट चलाएँ** (`test.runAtCaret`) सिर्फ़
कर्सर वाला टेस्ट चलाता है: RSpec में उस पंक्ति का example या group
(`rspec file:line`), Rails ऐप में उस पंक्ति का टेस्ट
(`bin/rails test file:line`), और साधारण Minitest में वह `def test_…` या
`test "…"` जिसमें कर्सर है (`-n test_name`)। फ़ाइल चलाएँ पूरी फ़ाइल चलाता है।
नतीजे [टेस्ट परिणाम](/docs/test-runner) में भरते हैं।

## डीबग करना

Ruby rdbg से डीबग होता है, जो Ruby के `debug` gem का डीबगर है और Ruby 3.1
और बाद के संस्करणों के साथ आता है। **डीबग: शुरू करें / जारी रखें** (`debug.start`: Emacs कीमैप में
`C-c C-d d`, VS Code, CUA और Sublime Text कीमैप में F5, IntelliJ IDEA कीमैप में Shift+F9 (macOS पर ⌃D)) या **फ़ाइल
डीबग करें** फ़ाइल को rdbg के तहत वैसे ही चलाता है जैसे [फ़ाइल चलाएँ](#running) उसे चलाता है, और
आपके ब्रेकपॉइंट पर रुकता है:

- **स्क्रिप्ट** `ruby` से और **फ़ाइल: आर्गुमेंट के साथ
  चलाएँ…** से सेट किए गए आर्गुमेंट के साथ चलती है;
- **RSpec** या **Minitest** फ़ाइल अपने टेस्ट चलाती है। **कर्सर वाला टेस्ट डीबग करें**
  सिर्फ़ कर्सर वाला टेस्ट चलाता है: RSpec में उस पंक्ति का example या group
  (`rspec file:line`), Rails ऐप में उस पंक्ति का टेस्ट
  (`bin/rails test file:line`), और साधारण Minitest में वह `def test_…` या
  `test "…"` जिसमें कर्सर है (`-n test_name`);
- **Rails** ऐप: `app/` या `config/` के अंदर किसी controller, model या दूसरी फ़ाइल पर डीबग
  `bin/rails server` शुरू करता है, और आप उसे जो भी अनुरोध भेजते हैं, वह
  आपके ब्रेकपॉइंट पर रुकता है। रोकें सर्वर को बंद करता है;
- **Sinatra** जैसा कोई **Rack** ऐप: उसकी `app.rb` (या `config.ru`) पर डीबग
  `rackup` के तहत उसका सर्वर शुरू करता है, और कोई अनुरोध उसी तरह आपके routes में
  रुकता है।

Ruby 4.0 और बाद के संस्करणों पर `bundle exec` के तहत चलने वाले सर्वर को अपनी `Gemfile` में `debug` gem
चाहिए (`gem "debug", group: :development`; Rails ऐप में यह पहले से
होता है): rdbg का डीबग सर्वर `irb` लोड करता है, जो अब डिफ़ॉल्ट gem नहीं है।
इसके बिना डीबग कंसोल rdbg का अपना संदेश दिखाता है जो इसे माँगता है। प्रोग्राम का आउटपुट
डीबग कंसोल में पहुँचता है। Ruby के
[अपवाद ब्रेकपॉइंट](/docs/debugging-breakpoints#exception-breakpoints), **Ruby: any raised exception**
और **Ruby: RuntimeError**, डिफ़ॉल्ट रूप से बंद रहते हैं, जैसे VS Code में।

## rdbg इंस्टॉल करना

Editora `rdbg` को वहाँ ढूँढता है जहाँ **सेटिंग्स →
डीबगिंग** के **Ruby (rdbg)** कार्ड पर सेट है, वरना PATH पर, वरना आपके अपने gem फ़ोल्डरों में (जैसे
`~/.local/share/gem/ruby/*/bin`)। कार्ड का **इंस्टॉल करें…**
`gem install --user-install debug` चलाता है, जो उसे आपके gem फ़ोल्डर में रखता है, क्योंकि
सिस्टम Ruby का अपना gem फ़ोल्डर root का होता है।

[launch.json](/docs/debugging-sessions#launchjson-configurations) का `rdbg` कॉन्फ़िगरेशन भी
`bundle exec` के तहत कोई स्क्रिप्ट चला सकता है, या `rdbg --open` से शुरू किए गए प्रोग्राम से अटैच हो सकता है।
