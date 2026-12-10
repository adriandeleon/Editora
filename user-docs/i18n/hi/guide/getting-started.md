---
title: शुरुआत
description: "Editora इंस्टॉल करें, अपनी पहली फ़ाइल खोलें, और कीबोर्ड-प्रथम बुनियादी बातें सीखें।"
source: a4694eb0183f
---

Editora इंस्टॉल करें, कोई फ़ोल्डर या फ़ाइल खोलें, और वे गिनी-चुनी कुंजियाँ सीखें जिनसे
यह तेज़ महसूस होता है।

## इंस्टॉल करना

हर रिलीज़ में नेटिव पैकेज होते हैं जो अपना Java रनटाइम साथ लाते हैं, इसलिए
और कुछ इंस्टॉल करने की ज़रूरत नहीं है। इन्हें
[रिलीज़ पेज](https://github.com/adriandeleon/Editora/releases/latest) से (या
[होम पेज](/) पर आपके OS को पहचानने वाले बटन से) पाएँ, या किसी पैकेज मैनेजर को
आपके लिए Editora लाने और अपडेट करने दें।

| आपका सिस्टम | सबसे अच्छा विकल्प | यह भी चलता है |
| --- | --- | --- |
| Apple Silicon वाला Mac | [Homebrew](#package-managers), या `Editora-<version>-macos-arm64.dmg` | |
| Intel Mac | `Editora-<version>-macos-x64.dmg` | |
| Windows x64 | `Editora-<version>-windows-x64.msi` | पोर्टेबल jar |
| Debian, Ubuntu, Mint (x64) | [apt रिपॉज़िटरी](#package-managers) | `.deb`, `.AppImage`, `.tar.gz` |
| Fedora, RHEL, openSUSE (x64) | `Editora-<version>-linux-x64.rpm` | `.AppImage`, `.tar.gz` |
| कोई भी अन्य Linux (x64) | `.AppImage` या `.tar.gz` | पोर्टेबल jar |
| Linux arm64 | `Editora-<version>-linux-arm64.tar.gz` | पोर्टेबल jar |

अगर आपके पास पहले से JDK 25 है, तो Linux x64, Linux
arm64 और Windows x64 के लिए एक पोर्टेबल jar भी है (`Editora-<version>-linux-x64.jar` आदि),
जिसे `java -jar` से चलाया जाता है; [कमांड-लाइन संदर्भ](/docs/cli) देखें। हर jar
अपने प्लैटफ़ॉर्म के लिए बनाया जाता है, इसलिए वही लें जो आपके सिस्टम से मेल खाता हो।

### macOS

अपने Mac के लिए `.dmg` डाउनलोड करें (Apple Silicon के लिए `macos-arm64`, Intel के लिए
`macos-x64`), उसे खोलें, और Editora को Applications में खींचें।

### Windows

`.msi` (x64) चलाएँ। यह कंप्यूटर के हर उपयोगकर्ता के लिए Editora इंस्टॉल करता है, इसलिए
Windows एडमिनिस्ट्रेटर अधिकार माँगता है। इंस्टॉलर आपको फ़ोल्डर चुनने देता है
और Start Menu समूह और डेस्कटॉप शॉर्टकट जोड़ता है।

### Linux

वह फ़ॉर्मैट चुनें जो आपके सिस्टम के अनुकूल हो। `.deb`, `.rpm` और `.AppImage` केवल x64
के लिए हैं; `.tar.gz` x64 और arm64 दोनों के लिए आता है। Debian और Ubuntu पर,
[apt रिपॉज़िटरी](#package-managers) वही `.deb` इंस्टॉल करती है और उसे अप-टू-डेट
रखती है।

```bash
# Debian / Ubuntu: adds an `editora` command and a menu entry
sudo apt install ./Editora-<version>-linux-x64.deb

# Fedora / RHEL / openSUSE: adds a menu entry; the launcher is /opt/editora/bin/editora
sudo dnf install ./Editora-<version>-linux-x64.rpm

# AppImage: no install step
chmod +x Editora-<version>-linux-x64.AppImage
./Editora-<version>-linux-x64.AppImage

# Tarball (x64 or arm64): adds an `editora` command and a menu entry
tar xzf Editora-<version>-linux-x64.tar.gz && cd editora-x86_64
./install.sh          # per-user  -> ~/.local/editora  (+ ~/.local/bin/editora)
sudo ./install.sh     # system    -> /opt/editora       (+ /usr/local/bin/editora)
./install.sh --uninstall   # remove it again
```

टारबॉल इंस्टॉल किए बिना अपनी जगह पर भी चलता है: निकाले गए फ़ोल्डर से
`./Editora/bin/Editora`। arm64 के लिए, फ़ाइल नाम में `linux-arm64` और
`cd editora-aarch64` का उपयोग करें।

`.deb` एक दूसरी मेनू एंट्री भी जोड़ता है, *Editora Expert Mode*, जो
फ़ाइल को कम से कम क्रोम वाली एक विंडो में खोलती है (देखें
[फ़ोकस मोड](/docs/workspace-layout#focus-modes)), और इसे टेक्स्ट और सोर्स फ़ाइलों के लिए
पूरे सिस्टम का डिफ़ॉल्ट बनाता है। आपकी अपनी प्रति-उपयोगकर्ता पसंद फिर भी प्राथमिक रहती है, और
पैकेज अनइंस्टॉल करने पर पिछले डिफ़ॉल्ट वापस आ जाते हैं। हर पैकेज में लॉन्चर कहाँ
रहता है, यह [कमांड-लाइन संदर्भ](/docs/cli) में देखें।

### पैकेज मैनेजर

पैकेज मैनेजर Editora डाउनलोड करता है, आपके लिए डाउनलोड की जाँच करता है और नई
रिलीज़ आपके दूसरे अपडेट के साथ इंस्टॉल करता है। Editora की अपनी अपडेट जाँच आपको बताती है कि
नया संस्करण मौजूद है, और **Editora अपडेट करें** पैकेज मैनेजर का
कमांड दिखाता है; अपडेट करने का काम पैकेज मैनेजर करता है।

**Homebrew (Apple Silicon वाला Mac)।** Editora अपने खुद के टैप में एक cask है। Intel
Mac ऊपर दी गई `macos-x64` `.dmg` का उपयोग करते हैं।

```bash
brew install --cask adriandeleon/tap/editora   # install
brew upgrade --cask editora                    # update to the latest release
brew uninstall --cask editora                  # remove it
```

cask वही साइन और नोटराइज़ किया हुआ ऐप Applications में इंस्टॉल करता है जो
`.dmg` में है।

**apt (Debian, Ubuntu और उनसे बने डिस्ट्रीब्यूशन, x64)।** Editora
[Vitrina](https://vitrina-project.dev) में है, जो Editora और उसके
सहोदर ऐप्स की apt रिपॉज़िटरी है, और डाउनलोड वाली उसी रिलीज़ कुंजी से साइन की गई है (देखें
[डाउनलोड की जाँच](#checking-a-download))। रिपॉज़िटरी एक बार जोड़ें:

```bash
sudo install -d -m 0755 /etc/apt/keyrings
curl -fsSL https://vitrina-project.dev/vitrina.asc | sudo tee /etc/apt/keyrings/vitrina.asc > /dev/null
sudo tee /etc/apt/sources.list.d/vitrina.sources > /dev/null <<'EOF'
Types: deb
URIs: https://vitrina-project.dev/apt
Suites: stable
Components: main
Architectures: amd64 arm64
Signed-By: /etc/apt/keyrings/vitrina.asc
EOF
sudo apt update
```

फिर:

```bash
sudo apt install editora      # install
sudo apt update && sudo apt install --only-upgrade editora   # update it
sudo apt remove editora       # remove it
```

यह डाउनलोड वाला ही `.deb` इंस्टॉल करता है, इसलिए ऊपर `.deb` के बारे में कही गई हर बात
लागू होती है। Vitrina में केवल नवीनतम रिलीज़ रहती है, और नई रिलीज़ प्रकाशित होने के
एक दिन के भीतर उसमें आ जाती है। रिपॉज़िटरी जोड़ने के बाद, पहले हाथ से इंस्टॉल किया गया `.deb`
`apt upgrade` से अपनी जगह पर अपग्रेड हो जाता है।

Windows के लिए winget पैकेज आने वाला है, पर अभी उपलब्ध नहीं है; तब तक
`.msi` का उपयोग करें।

### जाँचें कि यह चलता है

इंस्टॉल किए गए लॉन्चर से उसका संस्करण पूछें। यह संस्करण छापता है और
कोई विंडो खोले बिना बाहर निकल जाता है:

| पैकेज | कमांड |
| --- | --- |
| `.deb`, apt, `.tar.gz` | `editora --version` |
| `.rpm` | `/opt/editora/bin/editora --version` |
| `.AppImage` | `./Editora-<version>-linux-x64.AppImage --version` |
| macOS (`.dmg` या Homebrew) | `/Applications/Editora.app/Contents/MacOS/Editora --version` |
| Windows `.msi` | `editora-cli --version` (नए टर्मिनल में, ताकि अपडेट किया गया `PATH` लागू हो) |
| पोर्टेबल jar | `java -jar Editora-<version>-<platform>.jar --version` |

फिर Editora को अपने मेनू, Launchpad या Start Menu से शुरू करें।
**`View: Doctor`** (टूल मेनू में, **दृश्य: निदान**) आपके सिस्टम पर
मिले टूल की सूची देता है; [निदान](/docs/doctor) देखें।

### पहला लॉन्च

macOS ऐप Developer ID प्रमाणपत्र से साइन किया गया है और Apple द्वारा नोटराइज़ किया गया है।
पहली बार खोलने पर macOS एक बार पूछता है कि क्या इंटरनेट से डाउनलोड किया गया ऐप
खोलना है; **Open** (खोलें) पर क्लिक करें।

Windows इंस्टॉलर **साइन नहीं किया गया** है, इसलिए SmartScreen `.msi` को तब तक रोकता है जब तक
आप उसे अनुमति न दें, और उसके बाद आने वाला एडमिनिस्ट्रेटर प्रॉम्प्ट प्रकाशक का नाम
*Unknown* बताता है। चरण
[समस्या निवारण](/docs/troubleshooting#a-launcher-is-blocked-on-first-run) में हैं।

### डाउनलोड की जाँच

हर रिलीज़ अपनी हर फ़ाइल का SHA-256 `checksums_sha256.txt` में सूचीबद्ध करती है।
इसे फ़ाइल वाले फ़ोल्डर में ही डाउनलोड करें, फिर:

```bash
# Linux
sha256sum --ignore-missing -c checksums_sha256.txt

# macOS
grep macos-arm64.dmg checksums_sha256.txt | shasum -a 256 -c   # macos-x64.dmg on Intel
```

```powershell
# Windows (PowerShell): prints True when the file matches
$f = "Editora-<version>-windows-x64.msi"
(Get-FileHash $f).Hash -eq ((Select-String $f checksums_sha256.txt).Line -split '\s+')[0]
```

Linux डाउनलोड (`.deb`, `.rpm`, `.AppImage` और `.tar.gz`) में से हर एक के साथ
एक OpenPGP हस्ताक्षर (`.asc`) आता है, जो रिलीज़ के साथ
`editora-signing-key.asc` के रूप में लगी रिलीज़ कुंजी से बनाया गया है (फ़िंगरप्रिंट
`8486 A7AF 4FC8 FEE9 3D83 CDB4 EA5F A138 C2C0 9C4A`):

```bash
gpg --import editora-signing-key.asc
gpg --verify Editora-<version>-linux-x64.deb.asc Editora-<version>-linux-x64.deb
```

`.rpm` और `.deb` भीतर से भी साइन किए गए हैं, `rpm -K`, dnf और
`debsig-verify` के लिए।

हर रिलीज़ फ़ाइल का एक बिल्ड प्रोवेनेंस अटेस्टेशन भी होता है: एक साइन किया हुआ रिकॉर्ड
कि फ़ाइल Editora रिपॉज़िटरी के रिलीज़ वर्कफ़्लो ने टैग किए गए कमिट से बनाई थी।
Windows `.msi` के लिए यही एकमात्र हस्ताक्षर है।
[GitHub CLI](https://cli.github.com/) के साथ, किसी भी सिस्टम पर:

```bash
gh attestation verify Editora-<version>-windows-x64.msi \
  --repo adriandeleon/Editora --source-ref refs/tags/v<version>
```

उस फ़ाइल का नाम इस्तेमाल करें जो आपने डाउनलोड की है; `.dmg`, Linux पैकेज और jar
के लिए कमांड वही है।

### अपडेट करना और हटाना

Editora दिन में अधिकतम एक बार नई रिलीज़ की जाँच करता है, और तब स्टेटस बार
**अपडेट: X.Y.Z** दिखाता है। रिलीज़ नोट्स और Editora की इस प्रति को अपडेट करने का
तरीका देखने के लिए उस पर क्लिक करें, या About में **अपडेट उपलब्ध है** पर, या
**सहायता → Editora अपडेट करें** (`help.updateEditora`) चलाएँ। **सहायता → अपडेट जाँचें** तुरंत पूछता है, और
नई रिलीज़ मिलने पर वही पैनल खोलता है। Editora पहचानता है कि वह कैसे इंस्टॉल हुआ था (Homebrew,
`.dmg`, `.msi`, apt रिपॉज़िटरी, कोई `.deb`, कोई `.rpm`, AppImage, कोई
टारबॉल या कोई jar) और नीचे की तालिका की मेल खाती पंक्ति दिखाता है:

- **पैकेज मैनेजर के लिए,** कमांड, **कमांड कॉपी करें** के साथ।
- **डाउनलोड के लिए,** आपके सिस्टम और प्रोसेसर के लिए बनी फ़ाइल का एक **डाउनलोड करें**
  बटन।

Editora आपके लिए कुछ भी इंस्टॉल नहीं करता या कमांड नहीं चलाता, और वह कभी भी
उन फ़ाइलों को नहीं बदलता जो किसी पैकेज मैनेजर की हैं।

| पैकेज | अपडेट | हटाना |
| --- | --- | --- |
| macOS `.dmg` | नए Editora को Applications में खींचें और पुराने को बदल दें | Editora को Applications से Trash में ले जाएँ |
| Homebrew cask | `brew upgrade --cask editora` | `brew uninstall --cask editora` (`~/.editora/` बना रहता है) |
| Windows `.msi` | नया `.msi` चलाएँ; यह इंस्टॉल किए गए संस्करण की जगह ले लेता है | Windows सेटिंग्स में, **Apps → Installed apps**, फिर Editora का **Uninstall** |
| `.deb` | `sudo apt install ./Editora-<version>-linux-x64.deb` | `sudo apt remove editora` |
| apt रिपॉज़िटरी | `sudo apt update && sudo apt install --only-upgrade editora` | `sudo apt remove editora` |
| `.rpm` | `sudo dnf install ./Editora-<version>-linux-x64.rpm` | `sudo dnf remove editora` |
| `.AppImage` | फ़ाइल को नई फ़ाइल से बदलें | फ़ाइल हटाएँ |
| `.tar.gz` | नया टारबॉल निकालें और उसकी `./install.sh` चलाएँ (सिस्टम इंस्टॉल के लिए `sudo` के साथ) | `./install.sh --uninstall` (सिस्टम इंस्टॉल के लिए `sudo` के साथ) |
| पोर्टेबल jar | jar बदलें | jar हटाएँ |

Editora हटाने पर आपकी सेटिंग्स [कॉन्फ़िग फ़ोल्डर](/docs/configuration)
(`~/.editora/`) में बनी रहती हैं; उन्हें हटाने के लिए वह फ़ोल्डर भी हटाएँ।

### या सोर्स से चलाएँ

JDK 25+ चाहिए। Maven wrapper साथ में है (Windows पर `mvnw.cmd` का उपयोग करें)।

```bash
git clone https://github.com/adriandeleon/Editora.git
cd Editora
./mvnw javafx:run           # run the app
./mvnw -Pfatjar package     # build a self-contained jar
java -jar target/Editora-*.jar
```

## कोई फ़ोल्डर या फ़ाइल खोलें

नया इंस्टॉल **स्वागत** पेज पर खुलता है। सबसे ऊपर यह पूछता है **आपकी उँगलियाँ कौन-सी
कुंजियाँ जानती हैं?**: Emacs, CUA, Sublime Text, VS Code या IntelliJ
IDEA पर क्लिक करें और Editora का हर शॉर्टकट उसी के अनुसार चलेगा, या **Emacs रखें**। यह एक बार पूछता है;
नीचे [अपना कीमैप चुनें](#choose-your-keymap) इसे बाद में बदलता है। उसके नीचे,
**नए संस्करण जाँचें?** पूछता है कि क्या Editora दिन में एक बार GitHub से
नई रिलीज़ के बारे में पूछ सकता है (**रोज़ जाँचें** या **न जाँचें**); जब तक आप जवाब
नहीं देते तब तक कुछ नहीं भेजा जाता, और **सेटिंग्स → उन्नत** इसे बाद में बदलता है। उनके नीचे के बटन
अंदर जाने का सबसे तेज़ रास्ता हैं:

- **फ़ोल्डर खोलें…** किसी फ़ोल्डर को प्रोजेक्ट के रूप में खोलता है, उसकी फ़ाइल ट्री
  प्रोजेक्ट टूल विंडो में होती है। क्लिक करने पर आपके सिस्टम का फ़ोल्डर डायलॉग खुलता है; इसका शॉर्टकट
  Editora का अपना फ़ोल्डर प्रॉम्प्ट खोलता है, जहाँ आप पाथ टाइप करते हैं। किसी कोडबेस पर काम करने का यही सामान्य तरीका है; हर प्रोजेक्ट
  को अपनी विंडो मिलती है और वह अपनी खुली फ़ाइलें याद रखता है।
- **फ़ाइल खोलें…** एक अकेली फ़ाइल खोलता है।
- **नई फ़ाइल** एक खाली बफ़र शुरू करता है, और **Git रिपॉज़िटरी क्लोन करें…** एक
  रिपॉज़िटरी लाकर उसे खोलता है।

इनमें से हर एक पैलेट में एक कमांड भी है। पेज को कभी भी
**सहायता → स्वागत पृष्ठ** से या पैलेट में *दृश्य: स्वागत पृष्ठ* से फिर खोलें।

![Editora लोगो वाला स्वागत टैब, शॉर्टकट के साथ एक Start सूची (New File, Open File, Open Folder as a Project, Clone Git Repository, Command Palette), और Recent Projects और Recent Files सूचियाँ](/screenshots/docs/welcome.png "स्वागत पेज: कोई फ़ोल्डर या फ़ाइल खोलें, और उसी पेज से कीमैप या थीम बदलें।")

पेज उपयोग में चल रहे कीमैप और थीम भी दिखाता है; किसी को भी बदलने के लिए उस पर क्लिक करें।
Editora Emacs कीमैप के साथ शुरू होता है, इसलिए शॉर्टकट `C-x C-f`
(Ctrl+X, फिर Ctrl+F) और `M-x` (Alt+X) जैसे लिखे जाते हैं। अगर आप चाहें तो वहाँ VS Code, IntelliJ, Sublime
या CUA कीमैप चुनें, और दिखाया गया हर शॉर्टकट आपके
प्लैटफ़ॉर्म के नोटेशन में बदल जाता है। [कीमैप](/docs/keymaps) देखें।

Editora चलते समय उसे फिर से शुरू करने पर दूसरा एडिटर नहीं खुलता: लॉन्च
पहले से चल रहे एडिटर के पास जाता है। और अगर एडिटर कभी सामान्य रूप से बंद हुए बिना
रुक जाए, तो अगला लॉन्च आपके बिना सहेजे संपादन वापस देने की पेशकश करता है; देखें
[क्रैश रिकवरी](/docs/undo-history#crash-recovery)।

## अपना कीमैप चुनें

Editora पाँच कीमैप के साथ आता है: **Emacs** (डिफ़ॉल्ट), **CUA**, **Sublime Text**,
**VS Code**, और **IntelliJ IDEA**। स्वागत पेज पहले लॉन्च पर पूछता है कि कौन-सा।
बाद में बदलने के लिए: सेटिंग्स खोलें (टूलबार में गियर,
या पैलेट में "सेटिंग्स"), **कीमैप** पर जाएँ, और एक चुनें। बदलाव
तुरंत लागू होता है, और मेनू, टूलटिप और पैलेट में दिखाया गया हर शॉर्टकट उसके अनुसार बदलता है।
[कीमैप और की बाइंडिंग](/docs/keymaps) देखें।

### कुंजी नोटेशन पढ़ना

ये दस्तावेज़ Emacs कीमैप के कॉर्ड Emacs के तरीके से लिखते हैं:

- `C-` का अर्थ **Ctrl** है, `M-` का **Alt** (macOS पर **Option**), और `S-` का
  **Shift**। तो `M-x` का अर्थ Alt+X है और `C-S-f` का Ctrl+Shift+F।
- एक स्पेस किसी क्रम के चरणों को अलग करता है: `C-x C-f` का अर्थ Ctrl+X, फिर Ctrl+F है।
- `C-g` आधे टाइप किए गए क्रम को रद्द करता है।

## पहले कदम

Editora कीबोर्ड-प्रथम है। ये आपको चलाना शुरू कर देंगे:

| यह करें | Emacs कीमैप | VS Code कीमैप |
| --- | --- | --- |
| कमांड पैलेट खोलें (सब कुछ यहीं है) | `M-x` | `Ctrl+Shift+P` या `F1` |
| फ़ाइल खोलें (पाथ से; VS Code में, प्रोजेक्ट में नाम से) | `C-x C-f` | `Ctrl+P` |
| सहेजें | `C-x C-s` | `Ctrl+S` |
| फ़ाइल में किसी सिंबल पर जाएँ | `M-g i` | `Ctrl+Shift+O` |
| खुली फ़ाइलों के बीच बदलें | `C-x b` | (पैलेट) |
| मौजूदा फ़ाइल में खोजें | `C-s` | `Ctrl+F` |
| हर जगह खोजें | `M-S-x` | `Ctrl+Shift+E` |
| बुकमार्क टॉगल करें | `C-c m` | (पैलेट) |
| सेटिंग्स खोलें | (पैलेट) | `Ctrl+,` |

macOS पर VS Code कीमैप वहाँ `Cmd` का उपयोग करता है जहाँ तालिका `Ctrl` दिखाती है। CUA,
Sublime Text और IntelliJ IDEA कीमैप कुछ जगहों पर अलग हैं;
[की बाइंडिंग](/keybindings) पेज पर हर एक का टैब है।

इन्हें याद मत कीजिए। पैलेट खोलें, जो चाहिए उसके कुछ अक्षर टाइप करें,
और उसे चलाएँ। हर एंट्री अपनी कुंजी दिखाती है, इसलिए आप चलते-चलते शॉर्टकट सीख जाते हैं।
पूरी सूची [कमांड](/commands) और [की बाइंडिंग](/keybindings)
पेजों पर है।

![एक Java फ़ाइल पर कमांड पैलेट जिसमें fold टाइप किया गया है: View: Fold, Fold All, Toggle Fold और Fold Level 1 से 5, हर एक अपने कॉर्ड के साथ, नीचे हाइलाइट की गई पंक्ति का विवरण और कुंजियों का नाम बताने वाली एक संकेत पंक्ति](/screenshots/docs/command-palette.png "पैलेट में कुछ अक्षर टाइप करें और मेल खाते कमांड अपनी कुंजियों के साथ सामने आ जाते हैं।")

अगर आपको अभी नहीं पता कि आपका चाहा कमांड, फ़ाइल या सिंबल *किस* पिकर में है,
तो **हर जगह खोजें** चलाएँ और उसका नाम टाइप करें। देखें
[नेविगेशन और खोज](/docs/navigation#search-everywhere)।

अगर आप याद करने के बजाय ब्राउज़ करना पसंद करते हैं, तो एक **मेनू बार** भी है (फ़ाइल / संपादन /
खोजें / दृश्य / नेविगेट / कोड / चलाएँ / Git / टूल / विंडो / सहायता), जो
उन्हीं कमांड पर बना है, और हर आइटम अपनी मौजूदा की बाइंडिंग दिखाता है। उसका **सहायता**
मेनू आपके चल रहे संस्करण के दस्तावेज़ीकरण से जुड़ता है, और उसमें
**कीबोर्ड शॉर्टकट** (हर कमांड की कुंजियाँ, खोजने और बदलने योग्य) और
**स्वागत पृष्ठ** हैं। F10 Emacs और IntelliJ IDEA कीमैप में मेनू बार खोलता है
और बाकी में Ctrl+Shift+F10; देखें
[कीबोर्ड से मेनू और बटन](/docs/keymaps#menus-and-buttons-from-the-keyboard)।

जो कमांड अभी नहीं चल सकता वह गायब होने के बजाय सूची में धुंधला दिखता रहता है,
चाहे उसकी सुविधा बंद हो या उसके पास काम करने के लिए कुछ न हो।
धुंधली पंक्ति पर होवर करें और वह बताती है कि कारण कौन-सा है, और उस कमांड का नाम बताती है जो
इसे ठीक करेगा। यही मेनू बार, राइट-क्लिक मेनू और
ड्रॉप-डाउन में भी होता है: धूसर पंक्ति पर होवर करने से कारण दिखता है, स्क्रीन रीडर उसे
पंक्ति के साथ सुनाता है, और पंक्ति चुनने पर स्टेटस बार में वह बताया जाता है। (macOS पर मेनू
बार सिस्टम का होता है, और वहाँ पंक्ति केवल अक्षम होती है।)

## इसे अपना बनाएँ

- **थीम और फ़ॉन्ट**: सेटिंग्स खोलें और रूप-रंग पर जाएँ। Editora Light और Dark
  डिफ़ॉल्ट जोड़ी हैं। **सिस्टम** आपके सिस्टम की लाइट या डार्क
  सेटिंग का अनुसरण करता है, High Contrast जोड़ी 7:1 या उससे बेहतर पढ़ी जाती है, और ज़्यादा थीम और
  पाँच बंडल किए गए फ़ॉन्ट पिकर में हैं। [थीम और फ़ॉन्ट](/docs/themes-fonts) देखें।
- **कीमैप**: **सेटिंग्स → कीमैप** में कीमैप तुरंत बदलें, या
  अलग-अलग कमांड दोबारा बाइंड करें। [कीमैप और की बाइंडिंग](/docs/keymaps) देखें।
- **प्रोजेक्ट**: डिफ़ॉल्ट रूप से चालू। *प्रोजेक्ट: फ़ोल्डर खोलें…* (Emacs
  कीमैप में `C-x C-p`) किसी फ़ोल्डर को वर्कस्पेस के रूप में खोलता है, हर एक अपनी विंडो में, और **टेम्पलेट से नया
  प्रोजेक्ट** शुरू से एक प्रोजेक्ट का ढाँचा बनाता है। देखें
  [प्रोजेक्ट, विंडो और फ़ाइलें](/docs/workspace)।

## बड़ी सुविधाएँ चालू करना

**जब तक आप चालू न करें तब तक बंद** वे सुविधाएँ हैं जो कोड चलाती हैं या
नेटवर्क तक पहुँचती हैं। जो आप चाहते हैं उन्हें सेटिंग्स में सक्षम करें:

- **[प्लगइन](/docs/plugins)**।
- **[AI से मदद](/docs/ai)** और **[MCP सर्वर](/docs/mcp)**।
- **[सेटिंग्स सिंक](/docs/settings-sync)**, ताकि स्निपेट, संक्षिप्त रूप,
  टेम्पलेट, आपका शब्दकोश, और आपके बदले हुए शॉर्टकट कंप्यूटरों के बीच साझा हों
  (आप कौन-सा कीमैप उपयोग करते हैं, यह सिंक नहीं होता)।

**चालू, पर उनका टूल इंस्टॉल होने तक निष्क्रिय** वाला समूह बड़ा है:
**[Git](/docs/git)**, **[GitHub](/docs/github)**,
**[लैंग्वेज सर्वर](/docs/lsp)**, **[डीबगिंग](/docs/debugging)**,
**[Mermaid](/docs/markdown#mermaid-diagrams)**,
**[आरेख](/docs/diagrams)**, और **[Typst](/docs/typst)** डिफ़ॉल्ट रूप से
सक्षम हैं, और उनके बटन और पैनल तब दिखते हैं जब Editora को उनका ज़रूरी कमांड
मिल जाता है (`git`, `gh`, कोई लैंग्वेज सर्वर, कोई डीबग एडैप्टर, `mmdc`, आदि)। जिस फ़ाइल
का लैंग्वेज सर्वर मौजूद नहीं है, वह एक बैनर दिखाती है जो उसे इंस्टॉल करने की पेशकश करता है।
क्या मिला यह देखने के लिए *दृश्य: निदान* चलाएँ; देखें
[निदान](/docs/doctor)।

जिस फ़ोल्डर पर आपने [भरोसा](/docs/trusted-folders) नहीं किया है, उसमें वह लैंग्वेज
सर्वर इंतज़ार करता है जिसे लोड करने के लिए प्रोजेक्ट का बिल्ड चलाना पड़ता: Java
अपने Maven या Gradle बिल्ड के बिना शुरू होता है, और Kotlin, Scala, Rust, Ruby, C# और
Clojure सर्वर तब शुरू होते हैं जब आप **फ़ोल्डर पर भरोसा करें** पर क्लिक करते हैं।

प्रोजेक्ट, **[HTTP क्लाइंट](/docs/http-client)**,
**[HTML पूर्वावलोकन](/docs/html-live-preview)**, और
**[व्यक्तिगत नोट](/docs/bookmarks-notes)** शुरू से चालू हैं और उन्हें
और कुछ नहीं चाहिए।
