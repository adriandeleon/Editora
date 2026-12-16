---
title: Wsparcie AI
description: "Jednorazowe akcje AI i wbudowany agent kodowania, korzystające z API Anthropic, lokalnego modelu zgodnego z OpenAI, dostawcy Agenta Editora, Codex lub Claude Code CLI. Domyślnie wyłączone."
source: 084558b7a2a6
---

Editora ma opcjonalne AI, **domyślnie wyłączone**, które konfigurujesz sam. Składa
się z dwóch części: szybkich jednorazowych akcji i pełnego wbudowanego agenta.
Aby prowadzić kilka czatów z agentami obok siebie, każdy we własnym worktree, jest
też [ADE](/docs/ade), okno zbudowane wokół sesji agentów (alfa).

## Włączanie

1. Włącz **Włącz AI** w **Ustawienia → AI** (albo `view.toggleAiEnabled`). Ten
   główny przełącznik steruje wszystkim, co opisuje ta strona: gdy jest wyłączony, każda
   funkcja AI jest wyłączona, niezależnie od jej własnego ustawienia.
2. Włącz część, której chcesz używać: **Akcje AI** (`view.toggleAi`), **Agenta
   AI** (`view.toggleAgent`) albo obie.
3. Dla Akcji AI wybierz [dostawcę](#providers), podaj klucz lub
   punkt końcowy i naciśnij **Testuj połączenie** na stronie Akcje AI (albo uruchom
   **AI: Testuj połączenie**, `ai.testConnection`). Dla agenta zainstaluj agenta ACP
   i sprawdź jego polecenie w Ustawienia → Agent AI.
4. Uzupełnianie w wierszu ma własny przełącznik w Akcjach AI
   (`view.toggleAiCompletion`) i pozostaje wyłączone, dopóki go nie włączysz.

### Menu AI

Gdy główny przełącznik jest włączony, pasek menu ma menu **AI**, między Narzędzia
a Okno; po wyłączeniu AI menu znika. Zbiera to, co w innym wypadku jest
rozproszone po palecie i menu kontekstowych. Pozycje, których używasz na co dzień,
są na najwyższym poziomie; reszta jest poziom niżej:

- **Agent AI**: otwarcie go, rozpoczęcie sesji, przejście do czatu, dodanie
  zaznaczenia do promptu, poproszenie o poprawienie problemu przy kursorze, zatrzymanie;
  **Czaty** zawiera wznowienie sesji, listę czatów, następny i poprzedni
  czat, czaty w worktree, kopiowanie ostatniej odpowiedzi, pokazywanie każdego kroku i
  układ agenta;
- **Akcje AI** na kodzie przy kursorze (Wyjaśnij, Przejrzyj, Napraw, Wyjaśnij
  błąd, Zaproponuj nazwę), z **Edytuj z AI** dla tych, które go zmieniają
  (Przepisz, Uprość, Przekształć, Dodaj typy, Dodaj dokumentację, Wygeneruj testy) i
  **Generuj z AI** dla tych, które piszą coś gdzie indziej: komunikat commitu,
  opis pull requesta, wyrażenie regularne, polecenie powłoki;
- **Przejrzyj z agentem** (Przejrzyj zmiany, Od ostatniego przeglądu, Niezatwierdzone,
  Gałąź oraz Wyślij komentarze przeglądu do agenta), **Zmiany agenta w pliku** i
  **Cofnij turę**, dla tego, co zmienił agent;
- główny przełącznik AI i trzy podmenu ustawień, każde z przełącznikiem swojej części
  na górze: agenta, dostawcy Akcji AI (z uzupełnianiem w
  wierszu) oraz **Serwer MCP** i połączenie Claude Code, z których korzystają agenci
  zewnętrzni.

Pozycja, której część jest wyłączona, jest przygaszona, a jej podpowiedź podaje przełącznik,
który ją włącza.

![Ustawienia na stronie AI: włączony główny przełącznik Włącz AI z opisem oraz strony Agent AI i Akcje AI wymienione pod AI na pasku bocznym](/screenshots/docs/settings-ai.png "Ustawienia → AI: główny przełącznik każdej funkcji AI.")

## Akcje AI

Te akcje wywołują model bezpośrednio (strumieniowo) i włącza się je w **Ustawienia → Akcje
AI**:

| Akcja | Polecenie |
| --- | --- |
| Wygeneruj komunikat commitu z diffu zmian w indeksie | `ai.generateCommitMessage` |
| Wyjaśnij zaznaczenie (w nowym buforze Markdown) | `ai.explainSelection` |
| Przepisz zaznaczenie według instrukcji (można cofnąć) | `ai.rewriteSelection` |
| Napraw zaznaczenie albo problem pod kursorem na podstawie diagnostyki serwera języka (można cofnąć) | `ai.fixSelection` |
| Uprość zaznaczenie bez zmiany tego, co robi (można cofnąć) | `ai.simplifySelection` |
| Dodaj adnotacje typów, podpowiedzi typów lub adnotacje null (można cofnąć) | `ai.addTypes` |
| Przekształć zaznaczenie: styl funkcyjny, zwykłe pętle, async/await, JSON, YAML lub wpisany przez ciebie cel (można cofnąć) | `ai.convertSelection` |
| Napisz komentarz dokumentacyjny zaznaczenia i wstaw go (można cofnąć) | `ai.addDocs` |
| Napisz testy jednostkowe zaznaczenia w nowej karcie | `ai.generateTests` |
| Przejrzyj zaznaczenie pod kątem błędów (w nowym buforze Markdown) | `ai.reviewSelection` |
| Wyjaśnij problem pod kursorem albo zaznaczony błąd lub ślad stosu | `ai.explainError` |
| Zaproponuj nazwy dla symbolu pod kursorem, a potem zmień jego nazwę | `ai.suggestName` |
| Napisz wyrażenie regularne na podstawie opisu, w pasku wyszukiwania | `ai.regexFromDescription` |
| Napisz polecenie powłoki na podstawie opisu, w wierszu poleceń terminala | `ai.shellCommandFromDescription` |
| Napisz opis pull requesta na podstawie diffu gałęzi | `ai.generatePrDescription` |
| Zatrzymaj trwające generowanie | `ai.cancel` |
| Przetestuj połączenie z dostawcą | `ai.testConnection` |

**Przepisz zaznaczenie** i **Wygeneruj komunikat commitu** wstawiają tekst modelu do
twojej pracy, więc stosują odpowiedź tylko wtedy, gdy jest **kompletna**. Odpowiedź, która
została ucięta na limicie wyjścia modelu, skończyła się, bo połączenie zostało zamknięte, wróciła
pusta lub została odmówiona, jest odrzucana, a pasek stanu mówi, który to przypadek. Przepisanie
jest też odrzucane, jeśli zaznaczony tekst zmienił się w czasie generowania
odpowiedzi. Wyjaśnij
pisze do własnego bufora, więc częściowe wyjaśnienie jest zachowywane i oznaczane jako
niekompletne.

Przepisz odmawia zaznaczenia dłuższego niż 120 000 znaków, zamiast wysyłać
jego część, bo odpowiedź zastępuje całe zaznaczenie. Napraw, Uprość, Dodaj
typy i Przekształć to Przepisz z wbudowaną instrukcją, więc obowiązują je te same
zasady.

Pływający pasek nad zaznaczeniem ma **Wyjaśnij** i **Przepisz** oraz menu
**Więcej** z resztą. Podmenu **Akcje AI** w menu kontekstowym edytora
wymienia je wszystkie. Akcje, które zmieniają tekst, są pomijane w buforze
tylko do odczytu.

- **Napraw** bez zaznaczenia bierze wiersze problemu pod kursorem. Przekazuje
  modelowi komunikaty serwera języka dla tych wierszy; bez serwera prosi
  model, aby sam znalazł błędy. To także ostatnia pozycja szybkich
  poprawek (**Alt+Enter** albo żarówka) w wierszu z problemem, a żarówka pojawia się
  w takim wierszu, nawet gdy serwer nie ma własnej poprawki. Najechanie
  na problem pokazuje pod jego komunikatem odnośniki **Napraw z AI** i **Wyjaśnij**;
  podpowiedź pozostaje, gdy wskaźnik się na nią przesuwa.
- **Dodaj dokumentację** pisze komentarz dokumentacyjny używany w danym języku (Javadoc, JSDoc, KDoc,
  `///` i tak dalej) i wstawia go nad pierwszym wierszem zaznaczenia, z jego
  wcięciem. W Pythonie docstring trafia do wnętrza definicji, pod jej
  pierwszy wiersz.
- **Wygeneruj testy** otwiera nową, niezapisaną kartę nazwaną jak plik testów
  (`FooTest.java`, `test_foo.py`, `foo.test.ts`, `foo_test.go`). Zapisz ją tam, gdzie
  są twoje testy.
- **Zaproponuj nazwę** oferuje pięć nazw w liście wyboru. Wybrana trafia do
  monitu **Zmień nazwę** serwera języka, więc zmienia się każde użycie. Tam, gdzie żaden serwer
  nie umie zmieniać nazw, nazwa jest zamiast tego kopiowana do schowka.
- **Regex z opisu** (także przycisk AI na końcu opcji paska
  wyszukiwania) wstawia wzorzec do paska wyszukiwania z włączonymi wyrażeniami regularnymi. Wzorzec, który się nie kompiluje, jest zamiast tego kopiowany
  do schowka, a pasek stanu o tym mówi.
- **Polecenie powłoki z opisu** (także przycisk AI obok **+** terminala
  i menu kontekstowe terminala) wpisuje polecenie w wierszu poleceń terminala, ale go
  nie uruchamia; sprawdź je i naciśnij **Enter**. Jeśli żaden terminal nie jest
  gotowy, otwiera nowy i umieszcza polecenie w schowku.
- **Napisz opis pull requesta** otwiera **Utwórz pull request** z
  opisem w trakcie pisania. W tym formularzu **Napisz z AI** pod
  polem *Opis* robi to samo w dowolnym momencie. Zastępuje to, co zawiera pole
  opisu.

U góry strony **Akcje AI** jest plakietka stanu, która pokazuje, czy
dostawca odpowiada: zielone *Połączono* albo czerwone *Nie działa* z powodem.
Otwarcie Ustawień nie wysyła żadnego żądania. Editora sprawdza tylko wtedy, gdy strona Akcje AI
jest wyświetlona, jednym drobnym żądaniem, i ponownie pokazuje wynik z ostatnich trzech
minut, zamiast pytać dwa razy. **Testuj połączenie** obok plakietki
zawsze sprawdza ponownie. Gdy **Włącz AI** lub **Akcje AI** jest wyłączone, plakietka jest
szara i podaje wyłączony przełącznik, wiersze strony są przygaszone, a notka
mówi, który przełącznik włączyć.

Jest też **uzupełnianie w wierszu**: po przerwie w pisaniu przy kursorze pojawia się przygaszona,
jednowierszowa podpowiedź-duch, a **Tab** ją akceptuje. Korzysta z własnego szybkiego
modelu (domyślnie `claude-haiku-4-5`), oddzielnego od modelu akcji (domyślnie
`claude-opus-4-8`).

## Agent AI

**Agent AI** to czat z wbudowanym agentem kodowania przez
[Agent Client Protocol](https://agentclientprotocol.com) (ACP). Domyślnie jest to
adapter `claude-agent-acp` Claude Code, ale działa każdy agent ACP
(Ustawienia → Agent AI). Agent jest **zewnętrznym narzędziem instalowanym przez użytkownika, nigdy
nie jest dołączany**. Każdy klient ma kartę ze swoim poleceniem i wierszem mówiącym, czy
jest dostępny, na przykład *claude-agent-acp: znaleziono (/usr/local/bin/claude-agent-acp)*
albo *gemini: nie znaleziono*; karta używanego klienta jest oznaczona **W użyciu**.

Wybierz klienta na liście **Aktywny klient agenta**. Osiem to narzędzia zewnętrzne
z własnymi kartami, na których pole polecenia zastępuje domyślne polecenie;
dziewiąty, [Agent Editora](#editora-agent), jest wbudowany.

| Klient | Domyślne polecenie |
| --- | --- |
| Claude Code | `claude-agent-acp` (adapter ACP: `npm install -g @agentclientprotocol/claude-agent-acp`) |
| Claude Code CLI (Twój plan Claude) | `claude`, sam oficjalny program: zobacz [Claude Code CLI](#claude-code-cli) |
| Gemini CLI | `gemini --acp` |
| GitHub Copilot CLI | `copilot --acp` |
| Codex CLI | `codex-acp` (adapter ACP: `npm install -g @agentclientprotocol/codex-acp @openai/codex`, a potem `codex login`) |
| Qwen Code | `qwen --acp` |
| OpenCode | `opencode acp` |
| LM Studio / Bionic (OpenCode) | `opencode acp`, skierowany na model i lokalny punkt końcowy API ustawione dla LM Studio / Bionic na stronie Akcje AI |
| Agent Editora | brak: działa wewnątrz Editory |

Adapter Claude Code zmienił nazwę i Editora uruchamia już tylko nowe polecenie, `claude-agent-acp`. Stare, `claude-code-acp`, nie dostaje aktualizacji i nie jest już uruchamiane zamiast niego: jeśli czat podaje, że nie mógł uruchomić adaptera Claude Code, zainstaluj pakiet podany wyżej.

- Gdy [serwer MCP](/docs/mcp) jest włączony, każda nowa sesja dostaje też
  **własne narzędzia Editory**: twoje otwarte pliki, zmiany, które możesz cofnąć lub zatwierdzić,
  diagnostykę, wyszukiwanie, definicje i odwołania, komentarze przeglądu, wyniki
  testów i stan debugowania. Agent uruchamia w tym celu `editora mcp` Editory
  i pyta cię przed każdą akcją, tak jak przy swoich innych narzędziach. **Ustawienia → Agent
  AI → Daj agentowi narzędzia Editory** to wyłącza; zmiana obowiązuje od
  następnej sesji. Czaty w [ADE](/docs/ade) też je dostają, bez otwartego okna IDE.
- Jego odczyty plików widzą **niezapisany** tekst twoich otwartych buforów.
- Jego zmiany w otwartych plikach są stosowane jako **zmiany w buforze, które można cofnąć**, a ty je
  przeglądasz i zapisujesz.
- Zapis do pliku, który **nie jest otwarty**, trafia na dysk. Poprzedni tekst pliku
  jest najpierw zapisywany w [historii lokalnej](/docs/local-history)
  (wiersz o nazwie *Przed zapisem agenta*), a zapis jest odrzucany, jeśli tej kopii
  nie da się utworzyć. Przy wyłączonej Historii lokalnej zapis odbywa się bez kopii.
  Plik zachowuje swoje kodowanie, znacznik kolejności bajtów i znaki końca wiersza.
- **Nie może zastąpić tekstu, którego nie widział**. Zapis jest odrzucany, gdy plik
  lub bufor zmienił się od czasu, gdy agent ostatnio go odczytał, łącznie z tekstem wpisanym przez ciebie
  w międzyczasie; agent dostaje polecenie ponownego odczytania pliku.
- O akcję, która wymaga zgody, agent pyta w transkrypcji, bursztynową
  kartą: co agent chce zrobić, a przy zmianie pliku jej pierwsze wiersze
  (**Pokaż całą zmianę** pokazuje resztę). Wybierz, jak długo obowiązuje odpowiedź:
  **Zezwól raz**, **Zezwól w tej sesji** (do końca sesji agenta;
  inne czaty nadal pytają) albo **Zawsze zezwalaj w tym projekcie**. Wiersz na
  karcie mówi, co obejmuje zapamiętana odpowiedź: przy poleceniu program i jego
  podpolecenie (*polecenia zaczynające się od „git status”*, nigdy `git push`); przy
  zmianie zmiany plików w tym projekcie. Polecenie, które uruchamia powłokę lub
  interpreter albo łączy, potokuje, przekierowuje lub podstawia, jest zapamiętywane
  dla dokładnie tego tekstu i tylko na czas sesji. O zmianę poza projektem lub
  we własnych ustawieniach Editory agent pyta za każdym razem. Przycisk Odrzuć albo **Esc**
  odmawia tylko tym razem; odmowa nigdy nie jest zapamiętywana, chyba że wybierzesz
  własną odpowiedź agenta „nigdy”.
- Tab przechodzi do odpowiedzi na karcie; **↑** i **↓** przechodzą między nimi, **Enter**
  odpowiada, a **Esc** odmawia. Z dowolnego miejsca odpowiadają na nią polecenia **Agent: Zezwól**
  (`agent.permission.allow`), **Agent: Zezwól w tej sesji**
  (`agent.permission.allowAlways`) i **Agent: Odrzuć**
  (`agent.permission.reject`); „Zawsze” wybiera się wyłącznie na
  karcie. Karta nigdy nie przejmuje fokusu klawiatury, więc to, co piszesz w
  edytorze, zostaje tam, a przez chwilę po jej pojawieniu się kliknięcia, klawisze i
  polecenia na nią nie odpowiadają. Prośba wciąż otwarta, gdy tura się kończy, zamyka się
  bez odpowiedzi. Pasek stanu mówi, gdy jakaś czeka.
- **Ustawienia → Agent AI → Prośby zawsze dozwolone** pokazuje każdą odpowiedź „Zawsze zezwalaj
  w tym projekcie” wraz z jej projektem; **Usuń** (albo menu kontekstowe wiersza) cofa
  ją, a agent znów pyta.
- W folderze projektu, któremu nie zaufałeś, pierwszy prompt prosi najpierw o
  zaufanie folderowi, tak jak robią to serwery języka i budowanie: agent może wczytać
  własne ustawienia folderu przy starcie (Claude Code uruchamia hooki z jego
  `.claude/settings.json`). Jeśli odmówisz, nic się nie uruchamia.
- Działa w projekcie otwartym we własnym oknie: ten folder jest miejscem, w którym
  działa, a jego odczyty i zapisy plików są do niego ograniczone. Bez projektu
  folderem jest folder aktywnego pliku. Bez żadnego z nich agent dostaje nowy,
  pusty folder na własność, który tylko ty możesz otworzyć i który jest usuwany, gdy
  sesja się kończy; nigdy nie startuje w twoim folderze domowym. Nigdy nie może
  dotknąć własnej konfiguracji Editory ani metadanych kontroli wersji, takich jak
  `.git/`, a własny folder `.editora/` projektu może czytać, ale nie zapisywać
  (polecenia serwerów języka, wspólne konfiguracje uruchamiania i przeglądy).
- Gdy projekt okna się zmienia (na przykład zostaną wyłączone projekty),
  sesja się kończy, a panel o tym mówi. Następny prompt rozpoczyna nową sesję
  w nowym folderze, pytając najpierw, jeśli ten folder nie jest zaufany.
- W [dużym pliku bez cofania](/docs/undo-history#files-without-undo)
  zmianę agenta poprzedza kopia w Historii lokalnej, a gdy nie da się jej
  wykonać, zmiana jest odrzucana.
- Odpowiedzi pojawiają się w miarę strumieniowania. Zdalne obrazy w odpowiedzi nie są wczytywane;
  zamiast nich pokazywany jest tekst alternatywny i adres URL.
- Każdy prompt rozpoczyna turę, oznaczoną **Ty**, z plikiem i wierszem, które edytor
  wysłał razem z nim, pod spodem.
- Każde wywołanie narzędzia przez agenta to jednowierszowa karta: ikona rodzaju
  (odczyt, wyszukiwanie, edycja, uruchomienie, pobranie), jej tytuł i stan, który się zmienia
  w trakcie działania, kończąc się na ✓ lub ✗ i czasie trwania. Kliknij kartę albo
  naciśnij na niej Enter lub Space, aby ją otworzyć: wymienia pliki, których dotknęło wywołanie,
  każdy jako odnośnik do pliku w danym wierszu, oraz to, co wywołanie zwróciło. Wywołanie, które
  się nie powiodło, otwiera się samo. Wywołanie wciąż trwające, gdy tura się kończy, jest oznaczane
  jako zatrzymane.
- To, co agent myśli przed odpowiedzią (modele, które wysyłają swoje rozumowanie,
  takie jak reasoner DeepSeek), to jeden zwinięty wiersz, *Myśli…* w trakcie
  i *Myślał przez 4 s* potem. Otwórz go, aby to przeczytać.
- Transkrypcja podąża za najnowszym tekstem w miarę jego pojawiania się. Tylko samodzielne przewinięcie
  w górę (kółkiem myszy, paskiem przewijania lub Page Up) to zatrzymuje: wtedy pozostaje
  tam, gdzie czytasz, a **↓ Przejdź do najnowszych**, przewinięcie z powrotem do końca albo
  wysłanie promptu znów podąża za końcem.
- Wywołanie, które zmienia pliki, pokazuje zmianę: nagłówek jego karty mówi, ile
  wierszy dodało i usunęło, a dla Agenta Editora także błędy i
  ostrzeżenia, które serwer języka zgłasza potem w tych plikach (*Brak problemów*,
  *2 błędy*). Otwórz kartę, aby zobaczyć pierwsze zmienione wiersze każdego pliku.
- Tura, która zmieniła pliki, kończy się paskiem: ile plików, ile wierszy dodano
  i usunięto, odnośnik do każdego pliku, **Przejrzyj** (pliki sprzed tury
  w porównaniu z obecnymi, w jednej karcie diffu) i **Cofnij** (przywraca je, po zapytaniu).
- Nad promptem etykiety pokazują, co zostanie z nim wysłane. Pierwsza podaje plik i
  wiersz (lub zaznaczone wiersze), które edytor wysyła jako kontekst; jej × pomija
  kontekst tylko w następnym prompcie. **@ Dodaj kontekst** albo wpisanie `@` otwiera
  listę, z której można dołączyć więcej: zaznaczenie, problemy w aktywnym pliku lub we
  wszystkich otwartych plikach, zmiany Git względem `HEAD` oraz pliki i
  symbole projektu z [indeksu projektu](/docs/code-navigation#go-to-symbol-in-project). Up i Down poruszają się po liście,
  Enter lub Tab dołącza, Esc ją zamyka. Plik lub symbol jest wysyłany jako odnośnik,
  który agent odczytuje; zaznaczenie, problemy i zmiany Git są wysyłane jako tekst.
- **📎 Dołącz pliki** dodaje do promptu pliki z dowolnego miejsca na dysku; możesz
  też upuścić pliki na panel albo wkleić je (lub zrzut ekranu) do
  promptu. Obraz pojawia się jako miniatura nad promptem (kliknij miniaturę, aby zobaczyć cały obraz, × go usuwa); każdy inny plik jako etykieta. Plik tekstowy idzie z promptem jako tekst
  (do 256 KB); obraz (PNG, JPEG, GIF, WebP, do 5 MB) idzie jako obraz
  do agenta, który czyta obrazy, takiego jak Claude Code. Plik, który jest zbyt
  duży, nie jest tekstem albo jest obrazem dla agenta, który nie czyta obrazów (modele
  DeepSeek Agenta Editora nie czytają), nie jest wysyłany, a transkrypcja
  o tym mówi. Wklejony zrzut ekranu jest zapisywany w prywatnym pliku tymczasowym, usuwanym
  przy zamknięciu Editory.
- Wpisanie `/` na początku promptu wyświetla polecenia: `/new`, `/model`,
  `/mode`, `/agent`, `/history`, `/review`, `/undo`, `/copy` oraz polecenia
  oferowane przez agenta (własne polecenie agenta jest wpisywane, abyś mógł je wysłać).
- Up na początku promptu przywraca prompty wysłane w tym czacie
  (także w ponownie otwartym czacie); Down na jego końcu idzie z powrotem naprzód, aż do tego, co
  pisałeś.
- Zatrzymaj turę (Esc, **Zatrzymaj** lub **Agent: Zatrzymaj**), a jej prompt wróci do
  pola tworzenia, z tym, co było dołączone, abyś mógł go zmienić i wysłać ponownie.
  Nie zastępuje tego, co zacząłeś już pisać. Prompt, którego nie dało
  się wysłać (folder nie jest zaufany albo agent jest wyłączony), wraca w ten
  sam sposób.
- Prompt korzysta z klawiszy edycji twojej mapy klawiszy, tak jak inne monity: z
  mapą klawiszy Emacs C-a, C-e, C-f, C-b, M-f, M-b, C-d, C-k, M-d, C-y i reszta.
  C-n i C-p poruszają się po liście @ i / oraz po wysłanych promptach, tak jak Down
  i Up; C-g zamyka listę; C-y wkleja pliki lub obraz, tak jak Ctrl+V.
- Prompt wysłany w trakcie tury czeka jako etykieta **Następna:** i jest wysyłany, gdy
  tura się kończy; jej × go porzuca. Wyślij więcej, a każdy poczeka z własną
  etykietą: idą po jednej turze, w kolejności wysłania.
- Backspace w pustym prompcie zdejmuje ostatnią dołączoną etykietę. Tab dociera do
  każdego przycisku pola tworzenia (× etykiet, **@ Dodaj kontekst**, **📎 Dołącz
  pliki**), a w transkrypcji do **Kopiuj** odpowiedzi oraz **Wstaw** i **Nowa karta**
  bloku kodu, które pokazują się, gdy jest na nich klawiatura.
- W wąskim panelu dokowanym model i to, co sesja zużyła, przenoszą się do osobnego
  wiersza pod przyciskami.
- Nagłówek pokazuje tytuł sesji (jej pierwszy prompt). Pod promptem
  są tryb, model, to, co sesja zużyła i ile kosztowała, oraz pasek pokazujący,
  jak pełne jest okno kontekstu modelu (bursztynowy powyżej 70%, czerwony powyżej 90%).
- Blok kodu w odpowiedzi ma **Wstaw** (umieszcza kod przy kursorze
  aktywnego edytora, zastępując zaznaczenie, jako jedną zmianę, którą można cofnąć) i **Nowa
  karta** (otwiera go w nowej niezapisanej karcie, z podświetleniem dla jego języka) obok
  przycisku Kopiuj.
- W trakcie tury pasek stanu mówi, co robi agent (*Agent:
  Read Foo.java*); zmienia kolor na bursztynowy, gdy agent czeka na twoją odpowiedź.
  Kliknij go, aby pokazać panel.
- O pomoc agenta można poprosić tam, gdzie jest problem: **Popraw z Agentem AI** w
  wierszu okna Problemy, **Agent: Popraw problem przy kursorze**
  (`agent.fixProblemAtCaret`) w edytorze oraz **Zapytaj Agenta AI o ten
  błąd** przy nieudanym teście w Wynikach testów (wysyła błąd i
  ślad stosu). Panel się otwiera, a prompt zostaje wysłany albo czeka na
  trwającą turę. **Napraw agentem** w komentarzu przeglądu czeka w ten sam sposób.
- Gdy nic w nim jeszcze nie ma, panel oferuje sposoby na rozpoczęcie dla aktywnego pliku
  i projektu (wyjaśnienie pliku, poprawienie jego problemów, przegląd twoich niezatwierdzonych
  zmian). Gdy Agent Editora nie ma klucza API, oferuje zamiast tego **Skonfiguruj**,
  który otwiera jego stronę Ustawień.
- Tura, która się nie powiedzie, kończy się błędem i przyciskiem **Spróbuj ponownie**, który wysyła ten sam
  prompt i załączniki ponownie.
- Wskaż prompt lub odpowiedź (lub przejdź do nich klawiszem Tab), aby pokazać wiersz pod spodem: kiedy
  wiadomość wysłano (wskaż godzinę, aby zobaczyć pełną datę), **Kopiuj** oraz **Edytuj w polu
  polecenia** przy prompcie (wstawia jego tekst do pola promptu, za tym, co już
  napisałeś, aby go zmienić i wysłać ponownie) albo **Otwórz w nowej karcie** przy odpowiedzi (jej
  Markdown w nowej, niezapisanej karcie). Wiadomość wysłana dzisiaj pokazuje tylko godzinę;
  starsza pokazuje też datę, a czat odtworzony ponownie przez agenta nie pokazuje
  godzin. Możesz też kliknąć prawym przyciskiem odpowiedź lub prompt i wybrać **Kopiuj**.
  Odpowiedź jest kopiowana jako Markdown. **Agent: Kopiuj ostatnią odpowiedź**
  (`agent.copyLastAnswer`) kopiuje najnowszą odpowiedź z klawiatury.
- Transkrypcja jest ograniczona: jeden wpis mieści do 200 000 znaków (dłuższy
  wynik narzędzia zachowuje początek i mówi, ile ucięto), a cała
  transkrypcja do 1 000 000 znaków lub 2000 wpisów, przy czym najstarsze znikają
  pierwsze.

### Claude Code CLI

**Claude Code CLI (Twój plan Claude)** steruje oficjalnym programem `claude`
bezpośrednio, bez adaptera do zainstalowania. Czaty korzystają z planu Claude, na który
jest zalogowany `claude` (Pro, Max albo miejsce w planie Team lub Enterprise), tak jak Claude Code
w terminalu.

- Zainstaluj Claude Code z [claude.com/claude-code](https://claude.com/claude-code)
  i zaloguj się raz w terminalu przez `claude auth login`. Editora nigdy nie odczytuje
  poświadczeń Claude Code; uruchamia `claude` i pozwala mu zalogować się samodzielnie.
- Aby czat był rozliczany w twoim planie, Editora uruchamia `claude` bez żadnej
  zmiennej środowiskowej `ANTHROPIC_` (klucza API, tokenu ani innego punktu końcowego,
  które mogłeś ustawić dla innych narzędzi).
- Puste polecenie znajduje `claude` w `PATH` oraz tam, gdzie umieszczają go jego instalatory
  (`~/.local/bin`, `~/.claude/local`, Homebrew, globalny folder npm, w
  Windows `claude.exe` lub `claude.cmd` z npm), więc Editora uruchomiona z
  Docka lub menu Start też go znajduje. Ustaw polecenie na karcie na ścieżkę, aby użyć
  innego; słowa po nazwie programu są mu przekazywane.
- Jeśli `claude` brakuje lub nie jest zalogowany, czat o tym mówi i podaje, co zrobić.
  Wiersz agenta w [Doctor](/docs/doctor) znajduje `claude` w ten sam sposób i mówi,
  czy jest zalogowany.
- Obrazy dołączone do wiadomości (PNG, JPEG, GIF lub WebP) są wysyłane do Claude
  Code jako obrazy; obraz innego rodzaju jest podawany przez ścieżkę.
- Claude Code uruchamia własne narzędzia (odczyt i edycję plików, uruchamianie poleceń,
  wyszukiwanie) oraz narzędzia Editory jako serwer MCP, jak wyżej. Gdy ma
  narzędzia Editory, kilka wierszy dodanych do jego promptu systemowego prosi go, by wolał
  je tam, gdzie radzą sobie lepiej niż jego własne: diagnostyka po zmianie,
  definicje i odwołania zamiast przeszukiwania tekstu, ostatnie uruchomienie testów,
  historia lokalna. Nadal może używać własnych. **Ustawienia → Agent AI → Poproś
  agenta, by wolał narzędzia Editory** to wyłącza; inni agenci nie dostają tej
  prośby. Lista **Tryb**
  należy do Claude Code: **Pytaj** pyta przed każdą zmianą i poleceniem, **Edycja**
  zmienia pliki bez pytania, ale pyta przed poleceniami, **Plan** tylko przegląda;
  zatwierdzenie planu przełącza na Pytaj. **Auto** to tryb Auto z Claude Code
  Desktop: Claude Code sam podejmuje decyzje o uprawnieniach, sprawdzając ryzyko każdej
  akcji. Tam, gdzie twój plan lub wybrany model nie ma trybu Auto, Claude
  Code pozostaje w innym trybie lub do niego wraca, a lista Tryb pokazuje ten, w którym
  działa. Lista **Model** to ta, którą Claude Code oferuje dla twojego planu.
- Każda prośba Claude Code o zgodę to zwykła karta zgody, z
  diffem zmiany i menu zakresu; nic nie jest zapisywane w ustawieniach Claude Code.
  Tam, gdzie karta nie ma menu zakresu, **Zezwól w tym czacie** zachowuje własną
  regułę Claude Code tylko dla tego czatu, a przycisk podaje reguły, które
  zachowuje (na przykład **Zezwól w tym czacie: Bash(git log:\*)**); zachowywane są tylko reguły,
  które zezwalają na narzędzie, nigdy dodany folder ani zmiana trybu.
- Claude Code zapisuje pliki samodzielnie, a nie przez bufory Editory. Zanim
  zmieni plik, w dowolnym trybie, Editora zachowuje kopię w
  [historii lokalnej](/docs/local-history) i dodaje plik do zmian
  tury, więc [Przegląd](#reviewing-what-an-agent-changed) i cofnięcie tury go widzą.
  Zmiana jest odrzucana, jeśli tej kopii nie da się utworzyć, jeśli bufor pliku ma
  niezapisane zmiany (najpierw je zapisz lub odrzuć) albo jeśli plik należy do
  konfiguracji Editory, metadanych kontroli wersji lub folderu `.editora` projektu.
  Polecenie uruchomione przez Claude Code nadal może zmienić pliki bez kopii. Gdy
  Claude Code zmieni plik, który jest otwarty bez niezapisanych zmian, jego karta
  od razu pokazuje nowy tekst.
- **Zatrzymaj** przerywa Claude Code; jeśli nie zatrzyma się w ciągu kilku sekund, jest
  kończony, a następna wiadomość podejmuje czat na nowo. Ponowne otwarcie czatu z
  **Czatów** wznawia własną sesję Claude Code i pokazuje czat w poprzedniej postaci.
  Editora przechowuje to, co pokazywał każdy czat (twoje prompty, z nazwami załączników,
  ale bez ich kopii, odpowiedzi i karty narzędzi), w folderze
  konfiguracji, czytelne tylko dla ciebie; zachowywanych jest 40 najnowszych czatów, a **Usuń…**
  usuwa kopię czatu.

### Agent Editora

**Agent Editora** to własny agent Editory. Działa wewnątrz edytora,
bez niczego do zainstalowania, i rozmawia z dostawcą modelu wybranym na jego karcie w
**Ustawienia → Agent AI**, z własnym kluczem i modelem, oddzielnymi od Akcji AI.
Każdy dostawca ma własny klucz, więc zmiana dostawcy nigdy nie wysyła klucza jednego
dostawcy do innego:

| Dostawca | Punkt końcowy | Klucz |
| --- | --- | --- |
| DeepSeek (domyślny) | `https://api.deepseek.com/chat/completions` | wymagany |
| OpenRouter | `https://openrouter.ai/api/v1/chat/completions` | wymagany |
| LM Studio / Bionic | `http://127.0.0.1:1234/v1/chat/completions` | opcjonalny |
| Własny | dowolny adres URL chat-completions zgodny z OpenAI; adres serwera lub baza `/v1` jest uzupełniana | opcjonalny |

- Każdy prompt zawiera krótki opis tego, na co patrzysz:
  aktywny plik, wiersz kursora i otaczającą go metodę lub klasę,
  zaznaczenie, otwarte pliki oraz miejsce, w którym zatrzymał się wstrzymany debuger. Dlatego „co
  to robi?” działa bez wklejania kodu. **Dołączaj kontekst edytora do promptów**
  wyłącza także to.
- **Rozgląda się po projekcie tak, jak ty w edytorze:** **konspekt**
  pliku, kod źródłowy jednego symbolu (**read_symbol**), **definicja**,
  **odwołania** i **podpowiedź** z serwera języka, **symbole obszaru
  roboczego**, a do reszty **read_file**, **search**, **list_files**,
  **diagnostyka** i **stan git**. Każde wywołanie to wiersz w panelu.
- **Zmienia kod** przez **edit_file** (dokładny tekst, zastępowany raz, chyba że
  poprosi o każde wystąpienie), **write_file** (nowy plik albo krótki plik w
  całości) i **rename_symbol** (zmiana nazwy przez serwer języka, w wielu plikach;
  **LSP: Cofnij ostatnią refaktoryzację** ją cofa). Jego zmiany podlegają opisanym wyżej zasadom dla
  każdego agenta: otwarty plik dostaje niezapisaną zmianę, którą można cofnąć, plik, który nie jest
  otwarty, jest zapisywany po utworzeniu kopii w Historii lokalnej, a nic, czego nie odczytał, nie zostaje
  nadpisane. Po każdej zmianie dostaje **błędy i ostrzeżenia z serwera
  języka** dla pliku, więc poprawia to, co zepsuł, bez budowania.
- **Działa w edytorze:** **show_file** wysuwa plik na wierzch w danym wierszu,
  aby pokazać ci, o czym mówi; **list_commands** i **run_command**
  znajdują i uruchamiają własne polecenia Editory (budowanie, uruchamianie, testy, formatowanie, okno
  narzędzi), tak jak ty z palety; **open_project** otwiera folder jako
  projekt we własnym oknie, zostawiając ten czat tam, gdzie jest. Uruchomienie
  polecenia lub otwarcie projektu zawsze najpierw pyta, w każdym trybie, z **Zezwól
  w tym czacie** dla danego polecenia; tryb Plan ich nie oferuje. Nigdy nie
  uruchamia poleceń, które zakończyłyby czat (zamknięcie programu, ponowne uruchomienie, zamknięcie lub zmiana
  projektu), sterowałyby Agentem AI lub przełącznikami AI albo zmieniałyby ustawienie wtyczek, zaufania
  lub bezpieczeństwa.
- **Uruchamia i testuje:** **run_tests** uruchamia test w danym wierszu, całą klasę
  testów lub wszystkie testy projektu własnym narzędziem Editory do uruchamiania testów, więc
  uruchomienie pojawia się w oknie **Wyniki testów**, i dostaje z powrotem każdy błąd z
  komunikatem, śladem stosu i położeniem; **test_results** odczytuje ostatnie uruchomienie, twoje
  lub jego własne. **run_shell** uruchamia wiersz poleceń (budowanie, skrypt, `git`) w
  folderze projektu i dostaje jego kod wyjścia i wyjście; długie wyjście zachowuje
  początek i koniec. Oba najpierw pytają, w każdym trybie, a tryb Plan ich nie
  oferuje. **Zezwól w tej sesji** lub **Zawsze zezwalaj w tym projekcie** przy
  poleceniu obejmuje tylko ten sam program i podpolecenie (zezwolenie na `git status`
  nie zezwala na `git push`). Polecenie, którego drugie słowo nie jest zwykłym
  podpoleceniem (flaga, jak w `git --no-pager log`, albo ścieżka), polecenie uruchamiające
  powłokę, interpreter, inne polecenie lub inną maszynę (`bash`, `sh`,
  `python`, `node`, `env`, `xargs`, `sudo`, `ssh` i podobne), polecenie, którego
  podpolecenie uruchamia to, co po nim następuje (`npm exec`, `uv run`, `docker run`), lub
  ustawia to, co uruchomi się później (`git config`), oraz polecenie, które łączy, potokuje
  lub przekierowuje, są dozwolone tylko dla dokładnie tego tekstu i tylko na czas sesji.
  Zanim którekolwiek się uruchomi, pliki edytowane przez agenta są zapisywane, więc uruchomienie widzi jego
  zmiany. **Zatrzymaj** kończy trwające polecenie (i to, co ono uruchomiło) lub uruchomienie testów.
  W projekcie SSH, WSL lub kontenera run_shell działa na tym hoście,
  w tej dystrybucji lub tym kontenerze (gdy uruchamianie tam poleceń jest włączone i
  dla niego dozwolone), a Zatrzymaj kończy polecenie także tam.
- **Debuguje nieprzechodzący test:** **debug_test** uruchamia jeden test (lub jego klasę)
  w debugerze Editory z wybranymi przez siebie punktami przerwania i dostaje z powrotem
  miejsce, w którym test się zatrzymał: stos wywołań i zmienne wstrzymanej ramki.
  Stamtąd **evaluate** oblicza wyrażenie w tej ramce, a dostępne są też **debug_step**
  (continue, over, into, out), **debug_state** i **debug_stop**. Sesja
  należy do okna Debugowanie, więc możesz ją obserwować lub przejąć, a
  ustawione przez nią punkty przerwania pozostają na marginesie. Rozpoczęcie debugowania i
  obliczanie wyrażeń (co może uruchamiać kod) najpierw pytają; **Zezwól w tym czacie** przy
  obliczaniu obejmuje tylko to samo wyrażenie. Tryb Plan tylko odczytuje stan.
  **breakpoints** wyświetla, ustawia i usuwa twoje punkty przerwania, więc agent może
  zostawić jeden dla ciebie albo usunąć własne. W sesji [ADE](/docs/ade#the-agent-debugs-a-test)
  bez okna IDE otwartego na jej folderze test uruchamia zamiast tego własny debuger
  folderu.
- **Zna projekt Spring Boot:** **spring_mappings** znajduje obsługę
  adresu URL, **spring_beans** pokazuje, jak powiązane są ziarna (i wstrzyknięcie, któremu nie
  odpowiada żadne ziarno), a **spring_live** odczytuje mapowania, ziarna lub
  środowisko działającej aplikacji. Wszystkie trzy tylko odczytują; zobacz
  [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live).
- **Odpowiada w edytorze, nie tylko w czacie:** **add_review_comment**
  zostawia komentarz na wierszach, na marginesie i w oknie Komentarze przeglądu, abyś
  mógł na niego odpowiedzieć i go rozwiązać jak każdy komentarz przeglądu (umie też wyświetlać wątki,
  odpowiadać w nich i je rozwiązywać); **propose_edit** pokazuje zmianę jako diff do zaakceptowania
  lub odrzucenia, a nic się nie zmienia, dopóki nie zaakceptujesz; **show_on_map** prowadzi cię
  po miejscach, których dotyczy jego odpowiedź, na Mapie projektu, kartą na każdy przystanek
  z notatką obok, krok po kroku paskiem szlaku (niezapisanym szlakiem tylko do odczytu:
  nic nie jest zapisywane w projekcie). Żadne z nich samo nie zmienia
  pliku, więc tryb Plan je zachowuje.
- **Tryby**, na liście trybów w panelu: **Edycja** (domyślny) zmienia pliki
  bez pytania; **Pytaj** pyta przed każdą zmianą, z **Zezwól w tym
  czacie**, aby przestać pytać; **Plan** tylko przegląda i opisuje zmiany.
- Zapytania do serwera języka otwierają plik w **karcie w tle**, nigdy w twojej
  aktywnej, a te karty zamykają się, gdy tura się kończy (karta, którą zmieniłeś lub
  na którą się przełączyłeś w międzyczasie, zostaje). Każda ścieżka pozostaje wewnątrz folderu projektu,
  a odczyty plików widzą twój niezapisany tekst.
- Tura zatrzymuje się po 40 żądaniach do modelu, gdy to samo wywołanie narzędzia nie powiedzie się trzy
  razy albo gdy wykona dokładnie to samo wywołanie pięć razy (od trzeciego dostaje
  informację, że ma już tę odpowiedź), i mówi o tym; twoja następna wiadomość pozwala mu
  kontynuować.
- **Sekrety zostają na twoim komputerze.** Zanim cokolwiek trafi do modelu, każdy
  wynik narzędzia (odczytany plik, wyjście polecenia, trafienia wyszukiwania), kontekst
  edytora i dołączone pliki są skanowane, a znalezione w nich sekrety są zastępowane przez
  `[REDACTED:<kind>]`: dobrze znane klucze i tokeny (chmura, GitHub, GitLab, dostawcy
  AI, Slack, Stripe, Google, JWT), klucze prywatne (całe bloki oraz
  fragment klucza widoczny w zakresie wierszy, uciętym wyjściu długiego polecenia lub trafieniu wyszukiwania),
  hasła w
  adresach URL, wartości przypisane do nazw takich jak `password`, `token` lub `api_key` w
  plikach konfiguracyjnych i `.env` (nie symbole zastępcze takie jak `${API_KEY}` lub
  `changeme`), własne klucze API Editory oraz wartości twoich zmiennych
  środowiskowych, których nazwy wskazują na sekret. Agent dostaje informację, że wartości zostały ukryte, a
  zapis, który wstawiłby symbol zastępczy z powrotem do pliku, jest odrzucany, więc prawdziwy
  sekret nigdy nie zostaje nim nadpisany. To, co wpisujesz sam, jest wysyłane tak, jak to
  wpisałeś. Wiersze narzędzi w panelu pokazują, co zobaczył model.
- **Przetrzymuje gorszy moment u dostawcy.** Limit żądań, przeciążony
  lub zawodzący serwer albo zerwane połączenie są ponawiane do trzech
  razy, z oczekiwaniem 1, 2, a potem 4 sekundy (albo tyle, ile prosi dostawca, najwyżej
  30), co jest pokazywane jako myśl; nigdy po tym, jak pokazano już część odpowiedzi. Gdy
  czat przestaje mieścić się w oknie kontekstu modelu, jest skracany (zobacz
  niżej), a krok wysyłany ponownie; gdy jedna długa tura sama je wypełnia, usuwane są też
  starsze wyniki narzędzi tej tury (kilka ostatnich zostaje w całości). Tura,
  która nie powiedzie się po uruchomieniu narzędzi, zostaje w czacie z notatką o błędzie,
  więc następny prompt wie, co zmieniła. Odpowiedź ucięta na limicie długości modelu
  jest kontynuowana od miejsca, w którym się zatrzymała (najwyżej dwa razy), a model, który tylko myślał i nic
  nie powiedział, jest raz proszony o odpowiedź.
- `AGENTS.md` i `CLAUDE.md` projektu są przekazywane modelowi jako
  instrukcje projektu.
- Nagłówek panelu pokazuje, ile czat dotąd zużył i kosztował, na przykład
  *$0.0031 · 12k / 128k tokens*. Koszt opiera się na kwocie podanej przez dostawcę, gdy
  ją podaje (OpenRouter), w przeciwnym razie na jego cenniku; model bez znanej ceny
  pokazuje tylko tokeny.
- **Limit kosztów na czat** (domyślnie $0.50; 0 oznacza brak limitu): gdy czat go wyda,
  agent się zatrzymuje i mówi o tym, zamiast wysyłać następny prompt. Rozpocznij nowy
  czat albo podnieś limit.
- Lista modeli w nagłówku panelu zmienia model na resztę
  czatu. Ustawienie zmienione w Ustawieniach obowiązuje od następnego czatu.
- **Czaty są zachowywane między uruchomieniami.** Otwórz ponownie czat z listy historii (**Agent:
  Wznów sesję** albo `/history`), a jego prompty, odpowiedzi i wiersze narzędzi
  wrócą, a model znów ma cały czat. Nic nie jest uruchamiane ponownie: wywołanie
  narzędzia, które zostało przerwane (Editora została zamknięta lub uległa awarii w jego trakcie), jest pokazywane jako nieudane,
  a agent dostaje informację, że mogło ono zadziałać lub nie. Zachowywanych jest 40 najnowszych
  czatów, w folderze `agent-chats`
  [folderu konfiguracji](/docs/configuration#config-directory), czytelne tylko dla ciebie (w macOS i Linuksie
  folder i każdy plik należą tylko do ciebie od chwili utworzenia). Czat,
  który usuniesz, pozostaje usunięty, nawet gdy jego tura wciąż trwała.
- **Długie czaty są skracane.** Gdy żądanie wykorzysta trzy czwarte
  okna kontekstu modelu, treść starych wyników narzędzi jest usuwana (agent
  odczytuje ponownie to, czego potrzebuje), a jeśli to nie wystarcza, agent streszcza
  najstarsze tury i kontynuuje od streszczenia. Dwie ostatnie tury zawsze zostają
  w całości. **/compact** robi to od razu.
- Klucz jest przechowywany tak jak klucze Akcji AI, zgodnie z opisem w
  [Gdzie przechowywane są klucze API](#where-api-keys-are-kept), i jest odrzucany przez
  zwykłe `http` do czegokolwiek poza tym komputerem.

### Czaty

Kolumna **Czaty** po lewej stronie panelu Agent AI wyświetla czaty tego projektu,
od najnowszego, z informacją, kiedy każdy był ostatnio używany i który agent go prowadził;
otwarty jest oznaczony. Kliknij czat (albo zaznacz go i naciśnij Enter), aby go ponownie otworzyć, z
jego transkrypcją, gdy agent ją odtwarza (Agent Editora to robi). Wpisz tekst w
**Szukaj czatów**, aby filtrować po słowach w tytułach. Kliknij czat prawym przyciskiem (albo naciśnij
F2 lub Delete), aby wybrać **Zmień nazwę…** lub **Usuń…**; usunięcie czatu Agenta Editora
usuwa też jego zapisaną kopię, więc nie można go ponownie otworzyć. **Wszystkie czaty…**, pod
pustą listą, otwiera listę wyboru czatów wszystkich projektów (**Agent: Wznów
sesję**).

Kolumna pokazuje się sama, gdy panel jest szeroki, jak w
[układzie agenta](#agent-layout); przycisk z zegarem w nagłówku panelu (albo
**Agent: Pokaż lub ukryj listę czatów**) pokazuje ją lub ukrywa, a ten wybór jest potem zapamiętywany.
Zachowywanych jest 40 najnowszych czatów. Pasek boczny sesji w oknie [ADE](/docs/ade)
to ta sama lista: czat dodany, przemianowany lub usunięty w jednym z nich pojawia się w
obu.

**Agent: Następny czat** i **Agent: Poprzedni czat** (`Ctrl+Shift+]` i
`Ctrl+Shift+[`, `Cmd` na Macu; `Ctrl+Alt+Shift+]` i `[` w mapie klawiszy Sublime
w Linuksie i Windows, gdzie krótsze klawisze zwijają kod) otwierają czat poniżej lub powyżej
na liście, niezależnie od tego, czy kolumna jest widoczna. Czat w worktree wysuwa swoje okno
na wierzch, a następny krok kontynuuje od niego.

### Czaty we własnych worktree

**Agent: Nowy czat w worktree…** (także **Nowy czat w worktree…** w kolumnie
Czaty) rozpoczyna czat, który pracuje z dala od twoich plików: pyta, co agent
ma zrobić, tworzy dla niego worktree Git obok repozytorium
(`<repo>-agent-<task>`, na nowej gałęzi `agent/<task>` utworzonej z gałęzi, na której
jesteś; gdy gałąź o tej nazwie została po wcześniejszym czacie, brana jest następna wolna nazwa,
`agent/<task>-2` i tak dalej), otwiera go we własnym oknie w [układzie agenta](#agent-layout) i
wysyła tam zadanie jako pierwszy prompt. Uruchom ich tyle, ile chcesz; każdy działa
samodzielnie, a ty pracujesz dalej, i żaden nie dotyka plików pozostałych ani
twoich. Projekt, któremu ufasz, ma razem z nim zaufane swoje worktree.

**Agent: Przekaż do worktree…** robi to samo dla czatu, który już trwa,
gdy okaże się większy, niż myślałeś. Tworzy worktree z
gałęzi, na której jesteś, nazwany według tytułu czatu, przenosi tam twoje niezatwierdzone zmiany
(także nowe pliki; opuszczają ten folder), a ten sam czat jest kontynuowany w
oknie worktree, z całą swoją historią. To okno rozpoczyna nowy czat. Działa to
dla czatów Agenta Editora, między turami, gdy każdy otwarty plik jest zapisany.

Kolumna Czaty okna głównego też wyświetla te czaty, każdy z jego gałęzią i
informacją, czy jego agent **pracuje**, czy **czeka na ciebie** (zadał pytanie).
Kliknięcie czatu wysuwa jego okno na wierzch (albo je otwiera, ponownie otwierając czat). Menu
czatu w worktree dodaje:

- **Scal do \<branch\>**: zatwierdza wszystko, co czat zmienił w swoim worktree
  (z tytułem czatu jako komunikatem, przy działających hookach commitów) i scala
  jego gałąź z gałęzią, na której jesteś, tak jak **Git: Scal z bieżącą gałęzią…**, po
  zapytaniu cię. Nie wtedy, gdy jego agent wciąż pracuje, i nie wtedy, gdy pliki w oknie
  jego worktree są niezapisane (commit bierze to, co jest na dysku): najpierw
  je zapisz.
- **Usuń worktree…**: zamyka jego okno (pytając o niezapisaną pracę) i
  usuwa worktree, najpierw pytając, tak jak **Git: Zarządzaj drzewami roboczymi…**. Gałąź
  zostaje.

Gdy agent okna, którego nie używasz, o coś cię pyta lub kończy
turę, Editora wyświetla powiadomienie na pulpicie z nazwą folderu okna, dzięki czemu
możesz zostawić działające czaty i wrócić, gdy któryś cię potrzebuje. Wyłącz to przez
**Ustawienia → AI → Powiadom mnie, gdy czat w innym oknie mnie potrzebuje**.

### Układ agenta

**Widok: Układ agenta** (w AI → Czaty, `Ctrl+Shift+H`, `Cmd+Shift+H` na Macu)
oddaje czatowi Agenta AI całe okno, na czas, gdy delegujesz zadanie, zamiast
pisać kod samodzielnie. Nic się nie uruchamia ponownie: to samo okno, bufory, serwery
języka i czat. Pasek narzędzi i paski okien narzędzi znikają; pasek menu,
karty i pasek stanu zostają, a pasek stanu zaczyna się od własnego
wiersza czatu: jego trybu, zapełnienia kontekstu i tego, co zużył.

Czat to jedna wyśrodkowana kolumna: tytuł na górze, rozmowa i
prompt z trybem i modelem pod nim. Kroki, które tylko przeglądają (odczyt
pliku, wyszukiwanie), zwijają się w jeden dyskretny wiersz, który możesz otworzyć. Zmiana wprowadzona przez agenta
jest pokazywana otwarta, z pierwszymi zmienionymi wierszami i **Otwórz diff obok czatu**;
zwija się ponownie, gdy zaczyna się twój następny prompt. **Agent: Pokaż każdy krok** otwiera
każdy dyskretny wiersz, wyjście narzędzia i myśl czatu, gdy chcesz zobaczyć
dokładnie, co zrobił agent; uruchom go ponownie, aby przywrócić każdy do poprzedniego stanu.

Obok listy Czaty odnośniki **Obszar roboczy** otwierają obok czatu okna Projekt, Commit, Terminal,
Wyniki testów, Problemy i Debugowanie, każde z tym, co aktualnie
zawiera (zmienione pliki, ostatnie uruchomienie testów, problemy). Gdy agent
pokazuje ci plik albo otwierasz go z wiersza narzędzia lub z **Przejrzyj**, edytor
pojawia się obok czatu; układ pozostaje włączony. **Agent: Przejdź do czatu**
(`Ctrl+Shift+J`), przycisk u góry czatu lub kliknięcie wiersza czatu na pasku
stanu zamyka to, co jest obok czatu, i znów oddaje mu okno.
Uruchom ponownie **Widok: Układ agenta**, aby opuścić układ. Każde okno zapamiętuje go
razem ze swoim projektem; tryb Zen i tryb eksperta go kończą, a on kończy je.

`Ctrl+Shift+N` lub `Ctrl+Shift+U` (`Ctrl+Alt+J` w mapie klawiszy IntelliJ IDEA)
rozpoczyna nowy czat, a `Ctrl+Shift+.` pokazuje lub ukrywa listę
Czaty (`⇧⌘U` i `⇧⌘.` na Macu). Z terminala `editora --agent .` otwiera projekt
w ten sposób, a `--prompt "…"` i `--resume` wysyłają pierwszy prompt lub ponownie otwierają
ostatni czat projektu (zobacz [Wiersz poleceń](/docs/cli#flags)).

### Dodawanie kodu do promptu

Trzy polecenia wstawiają kod do pisanego promptu, bez wysyłania go, więc
możesz dopisać pod nim swoje pytanie:

- **Agent: Dodaj zaznaczenie do promptu**: zaznaczone wiersze lub wiersz kursora,
  ze ścieżką pliku i numerami wierszy.
- **Dodaj wątek przeglądu do promptu agenta**: [wątek przeglądu](/docs/code-review)
  przy kursorze, jego komentarze i wiersze w obecnej postaci.
- **Diff: Dodaj zmianę do promptu agenta**: zmiana przy kursorze diffu (przesuwasz go
  następną i poprzednią zmianą diffu), jako zunifikowany fragment.

Każde z nich otwiera panel Agent AI i dodaje blok za tym, co już
napisałeś. Aby zamiast tego agent od razu naprawił wątek, użyj **Napraw wątek
przeglądu agentem**.

### Przegląd zmian agenta

Każda tura Agenta AI (prompt i jego odpowiedź) zachowuje zapisane przez siebie pliki w takiej postaci,
w jakiej były przed pierwszym zapisem. Zmiany od klienta [MCP](/docs/mcp) są zachowywane
w ten sam sposób; nie mają tur, więc liczą się jako jedna tura, dopóki nie miną dwie minuty
bez zmiany. Claude Code w terminalu też jest śledzony, gdy zainstalowana jest jego wtyczka
Editory: zanim zapisze plik, hook wtyczki informuje Editorę,
która zachowuje plik w dotychczasowej postaci, a każda tura Claude Code staje się tutaj jedną turą. Gdy tura zmieniła pliki, pasek stanu mówi, ile, a
tura Agenta AI kończy się paskiem, którego **Przejrzyj** i **Cofnij** robią to, co dwa
polecenia poniżej robią dla tej tury. Gdy Editora przestaje przechowywać tę turę (przechowuje
ostatnie 20, mniej dla bardzo dużych plików), przyciski jej paska o tym mówią.

- **W edytorze** każdy wiersz zmieniony przez agenta, którego nie przejrzałeś,
  ma bursztynowy znacznik na marginesie, obok paska Git (klin w miejscu, gdzie
  usunął wiersze), i na minimapie. Znaczniki porównują plik z tekstem,
  który ostatnio przejrzałeś, więc pozostają poprawne, gdy piszesz. Kliknij znacznik albo użyj
  **Agent: Pokaż zmianę** (`agent.peekChange`), aby zobaczyć kartę pokazującą, co
  zmiana zastąpiła, z **Zachowaj** (znacznik znika, tekst zostaje) i **Cofnij**
  (stare wiersze wracają jako jedna zmiana, którą Edycja → Cofnij odwraca).
  **Agent: Następna zmiana** i **Agent: Poprzednia zmiana** przechodzą między nimi;
  **Agent: Zachowaj zmianę**, **Agent: Cofnij zmianę**, **Agent: Zachowaj wszystkie zmiany w
  pliku** i **Agent: Cofnij wszystkie zmiany w pliku** działają przy kursorze lub na
  całym pliku. Twoje własne zmiany wewnątrz zmiany agenta liczą się jako jej część, dopóki
  jej nie zachowasz. Naciśnięte tuż po pisaniu, zanim znaczniki nadążą, Zachowaj
  i Cofnij nic nie robią i proszą o ponowienie za chwilę; w zawężonym
  pliku Cofnij dla zmiany, która wychodzi poza region, prosi najpierw o jego
  poszerzenie. Dla pliku utworzonego przez agenta Cofnij wszystkie pokazuje plik w
  drzewie projektu, aby można go było tam usunąć. Znaczniki trwają, dopóki nie zachowasz
  zmian lub nie zamkniesz Editory, i sięgają wstecz o ostatnie 20 tur.
- Poza edytorem plik ze zmianami agenta do przejrzenia ma bursztynową kropkę na
  karcie i bursztynowy znacznik w drzewie projektu, otwarty czy nie, a pasek
  stanu liczy te pliki (*2 pliki ze zmianami agenta do przejrzenia*). Kliknij
  licznik albo użyj **Agent: Przejrzyj następną zmianę** (`agent.reviewNext`), aby przejść do
  następnej zmiany: w aktywnym pliku albo do pierwszej w następnym pliku. Pasek
  podsumowania tury ma **Zachowaj wszystko**, które zachowuje każdą zmianę tury,
  i **Zapisz wszystko**, które zapisuje otwarte pliki pozostawione przez turę jako niezapisane (plik
  zapisany przez agenta, gdy był zamknięty, jest już na dysku). Możesz też poprosić
  Agenta Editora o zapisanie: jego narzędzie **save_file** zapisuje wskazane przez ciebie pliki, jako
  zmianę (tryb Pytaj najpierw pyta, tryb Plan nie zapisuje).
- **Agent: Przejrzyj zmiany** otwiera ostatnią turę, która zmieniła pliki, jako jedną
  kartę przeglądu: każdy plik sprzed tury w porównaniu z obecnym. Prawa strona
  to twój plik, więc możesz wycofać pojedynczą zmianę z lewej strony, jak w każdym
  diffie twojego pliku.
- **Cofnij turę**, nad tym przeglądem (albo **Agent: Cofnij turę**), przywraca każdy
  plik zmieniony przez turę do stanu sprzed tury, po zapytaniu. Każdy plik
  dostaje jedną zmianę, którą można cofnąć, i nic nie jest zapisywane. Plik utworzony przez turę
  zostaje do usunięcia przez ciebie. Pasek stanu liczy przywrócone pliki, bez tych,
  które są tylko do odczytu, już są w poprzedniej postaci lub zostały usunięte. Cofnięcie starszej tury
  wycofuje też to, co późniejsze tury zmieniły w tych samych plikach; pytanie
  wymienia te tury.
- **Agent: Przejrzyj zmiany od ostatniego przeglądu** pokazuje tylko to, co agenci zmienili
  po tym, jak ostatnio otworzyłeś jeden z tych przeglądów. Każdy plik jest pokazany tak, jak go wtedy
  widziałeś, w porównaniu z obecnym. Plik, którego nigdy nie przejrzałeś, jest pokazany od stanu sprzed
  pierwszego zapisu agenta, a plik bez niczego nowego jest pomijany. Każdy
  otwarty przegląd zmian agenta liczy się jako obejrzenie jego plików.
- **Przełącznik zakresu** znajduje się u góry tych przeglądów: **Ostatnia tura**, **Od
  przeglądu**, **Niezatwierdzone** i **Gałąź**. Wybierz jeden, a jego przegląd otworzy się
  w miejsce bieżącego, więc przegląd obok czatu podąża za tym, co
  chcesz zobaczyć. **Niezatwierdzone** to każda zmiana od ostatniego commitu, łącznie z nowymi plikami.
  **Gałąź** to to, co ta gałąź zmienia, odkąd odeszła od domyślnej
  gałęzi (z origin, a w przeciwnym razie main, master, trunk lub develop), łącznie z niezatwierdzonymi zmianami,
  tak jak pokazałby to jej pull request. **Agent: Przejrzyj niezatwierdzone
  zmiany** i **Agent: Przejrzyj zmiany gałęzi** otwierają te dwa z
  palety poleceń.

Ostatnie 20 tur jest przechowywanych, dopóki okno jest otwarte, łącznie najwyżej
około 64 MB tekstu plików; powyżej tego najstarsze tury znikają pierwsze, a tury, której
już nie ma, nie można przejrzeć ani cofnąć. Zapis, którego agentowi odmówiono
lub który się nie powiódł, nie jest częścią jego tury. Gdy przechowywanych jest więcej niż jedna tura, oba
polecenia najpierw pytają, którą turę, z najnowszą na górze.

Zanim tura po raz pierwszy zmieni otwarty plik, [historia lokalna](/docs/local-history)
zachowuje plik w dotychczasowej postaci, z etykietą tury (na przykład *Przed Tura 3 ·
Claude Code*), więc tura ma punkt przywracania także po zamknięciu okna. Plik
zapisany, gdy nie był otwarty, dostaje już wiersz *Przed zapisem agenta*.

Polecenia: `tool.agent` (okno narzędzi), `agent.addSelection`, `agent.copyLastAnswer`, `agent.reviewNext`, `agent.peekChange`, `agent.keepChange`, `agent.undoChange`, `agent.nextChange`, `agent.previousChange`, `agent.keepFile`, `agent.undoFile`, `agent.fixProblemAtCaret`, `agent.permission.allow`, `agent.permission.allowAlways`, `agent.permission.reject`, `agent.reviewChanges`, `agent.reviewSinceLastReview`, `agent.reviewUncommitted`, `agent.reviewBranch`, `agent.revertTurn`, `agent.newSession`,
`agent.resumeSession`, `agent.selectClient`, `agent.selectMode`,
`agent.selectModel`, `agent.stop`. AI jest chronione głównym przełącznikiem **Włącz AI**
(domyślnie wyłączonym) w **Ustawienia → AI**.

![Karta MCP agent: changes (2 files): przycisk Cofnij turę, dwa zmienione pliki, każdy z polem wyboru, i 0 z 2 obejrzanych oraz diff obok siebie pierwszego pliku, ze stanem sprzed agenta po lewej i drzewem roboczym po prawej](/screenshots/docs/agent-review-changes.png "Wszystko, co agent zmienił w jednej turze, plik po pliku.")

## Dostawcy

Wybierz dostawcę w Ustawieniach:

- **API Anthropic**: klucz API pochodzi ze zmiennej środowiskowej `ANTHROPIC_API_KEY`
  lub z nadpisania w Ustawieniach; modele można konfigurować.
- **Lokalny (zgodny z OpenAI)**: skieruj każdą funkcję AI na **LM Studio**,
  **Ollama** lub dowolny serwer zgodny z OpenAI. Ma własny punkt końcowy, model akcji
  i model uzupełniania w wierszu oraz opcjonalny klucz dla serwera, który go wymaga.
- **LM Studio / Bionic**: osobny lokalny dostawca z własnym punktem końcowym,
  modelem akcji, modelem uzupełniania w wierszu i opcjonalnym tokenem. Może też dostarczać model
  dla ustawienia agenta ACP **OpenCode** bez pisania plików konfiguracyjnych OpenCode.
  Dla tego ustawienia zainstaluj OpenCode CLI, wybierz **LM Studio / Bionic** na
  stronie Akcje AI i wypełnij jego model (ustawienie go wymaga; same Akcje AI
  nie muszą być włączone). Zmieniony model, punkt końcowy lub token obowiązuje
  od następnej sesji agenta.
- **Agent Editora**: Akcje AI używają dostawcy, punktu końcowego, modelu i klucza [Agenta Editora](#editora-agent),
  więc jeden klucz DeepSeek lub OpenRouter obsługuje
  oba. Pola na stronie Akcje AI pokazują te wartości, ale nie mogą ich
  zmienić; zmień je na karcie Agenta Editora. Uzupełnianie w wierszu używa tego samego
  modelu.
- **Codex**: używa zainstalowanego przez użytkownika adaptera `codex-acp` i istniejącego logowania
  do Codex dla każdej akcji AI. Zainstaluj oba przez
  `npm install -g @agentclientprotocol/codex-acp @openai/codex`, a następnie zaloguj się
  przez `codex login`. Samo `codex` uruchamia program terminalowy i nie można go tu
  użyć. Te akcje używają
  osobnych sesji tylko tekstowych i nie naruszają twojego czatu Agenta. Codex ma
  własne pole **Model** (puste oznacza domyślny model Codex). Uzupełnianie w wierszu jest
  niedostępne z tym dostawcą i nie przyjmuje on klucza API ani punktu końcowego.
- **Claude Code CLI**: każda akcja AI działa przez oficjalny program `claude`,
  zalogowany przez `claude auth login`, więc korzysta z twojego planu Claude Pro, Max,
  Team lub Enterprise zamiast klucza API. To ten sam program, którego używa klient
  **Claude Code CLI** Agenta AI: ustaw jego ścieżkę raz, w
  **Ustawienia → Agent AI → Claude Code CLI** (puste znajduje `claude` w twoim
  `PATH` lub w `~/.local/bin`). Każda akcja uruchamia `claude` raz, w pustym
  folderze tymczasowym, z wyłączonymi wszystkimi narzędziami i serwerami MCP: tylko
  odpowiada, a Editora stosuje tekst. Działa w trybie bezpiecznym Claude Code,
  więc twoja własna konfiguracja pozostaje poza nim: żaden plik `CLAUDE.md` ani auto-pamięć
  nie idzie z promptem, a twoje hooki, zainstalowane wtyczki i ich umiejętności,
  własne polecenia, agenci i style wyjścia nie są wczytywane. Twoje logowanie i
  model działają jak zwykle; ustawienia zarządzane przez twoją organizację (ustawienia zasad)
  nadal obowiązują. `claude` zbyt stary, by mieć tryb bezpieczny (`claude --help` wymienia
  `--safe-mode`), wczytuje twoją konfigurację tak, jak w terminalu. Anulowanie lub
  przekroczenie czasu kończy `claude` i każdy program, który uruchomił. **Model** jest opcjonalny (`haiku`,
  `sonnet`, `opus` lub pełny identyfikator modelu; puste oznacza domyślny model CLI). **Testuj
  połączenie** sprawdza, czy `claude` zostaje znaleziony i jest zalogowany, bez wydawania
  czegokolwiek, oraz czy model jest pusty, jest jednym z aliasów CLI albo pełną nazwą
  modelu: źle wpisany alias, taki jak `sonet`, pokazuje się na czerwono zamiast zielonej
  plakietki, przy której wszystkie akcje by się nie powiodły. Gdy wybrany jest Codex lub Claude Code CLI,
  strona Akcje AI pokazuje własną notkę tego dostawcy pod
  **Dostawca** i ukrywa wiersze punktu końcowego, klucza API i modelu uzupełniania w wierszu, a
  **Ustaw punkt końcowy**, **Ustaw klucz API** i **Ustaw model uzupełniania** w menu AI są
  przygaszone. Uzupełnianie w wierszu jest niedostępne z tym dostawcą i nie przyjmuje on
  klucza API ani punktu końcowego.

Gdy Akcje AI są włączone i połączone, menu kontekstowe edytora ma
podmenu **Akcje AI** z każdą akcją, która działa na zaznaczeniu lub
kursorze (Wyjaśnij, Przejrzyj, Napraw, Wyjaśnij błąd, Zaproponuj nazwę, Przepisz i pozostałe
edycje). Wygenerowane bufory `explanation.md`, `review.md` i `error.md` pokazują
dostawcę i model odpowiedzi, gdy serwer go zgłasza. Żądanie, które się nie powiedzie
lub skończy, zanim nadejdzie jakikolwiek tekst, zamyka otwartą przez siebie pustą kartę wyniku (Wyjaśnij,
Przejrzyj, Wyjaśnij błąd, omówienie przeglądu i Wygeneruj testy); pasek
stanu mówi dlaczego.

Każdy dostawca ma **własny** zapisany klucz, punkt końcowy i modele: pola
Ustawień pokazują tylko wartości wybranego dostawcy, więc zmiana dostawcy nigdy nie wysyła
klucza jednego dostawcy na serwer innego. Rezerwowe `ANTHROPIC_API_KEY` dotyczy tylko dostawcy
Anthropic. Ponadto Editora nie dołączy klucza do zwykłego punktu końcowego `http://` na innym
komputerze: odmawia przed połączeniem i prosi o użycie `https` lub adresu
loopback, więc twój klucz nigdy nie przechodzi przez sieć jawnym tekstem. Zwykłe http na
`127.0.0.1` (typowa ścieżka lokalnej inferencji) nie jest tym objęte.

### Gdzie przechowywane są klucze API

Klucz wpisany w Ustawieniach, dla dowolnego dostawcy, jest przechowywany w **systemowym
breloku kluczy**: pęku kluczy macOS (Keychain), Menedżerze poświadczeń Windows lub w Secret
Service w Linuksie (GNOME Keyring lub KWallet, przez libsecret). Klucz znaleziony w
`settings.json`, gdy brelok kluczy jest dostępny, jest przenoszony do breloka przy starcie;
opuszcza plik dopiero wtedy, gdy brelok go zapisze i zwróci ten
sam tekst. Notka pod **Klucz API** na stronie Akcje AI
mówi, gdzie są klucze.

Gdy żaden brelok kluczy nie odpowiada (libsecret nie jest zainstalowane albo nie działa żadna usługa Secret Service,
jak na komputerze bez interfejsu graficznego lub w sesji SSH), klucze są zapisywane we
własnym zaszyfrowanym pliku, `keys/secrets.enc` w
[folderze konfiguracji](/docs/configuration) (`~/.editora/keys/secrets.enc`), nigdy w
`settings.json`. Jest szyfrowany algorytmem AES-256-GCM losowym kluczem, który Editora
generuje obok niego, `keys/secrets.key`; tam, gdzie system plików ma uprawnienia,
folder i oba pliki są czytelne tylko dla ciebie. Notka o tym mówi. To samo
dzieje się, gdy brelok, który przechowuje twoje klucze, nie odpowiada przy starcie (klucz
wpisany w tej sesji trafia do pliku i przenosi się do breloka, gdy ten znów
odpowie), oraz gdy brelok odmawia przyjęcia klucza.

Klucz, który starsza wersja Editory zostawiła w `settings.json` lub w jego kopii zapasowej,
jest przy następnym starcie przenoszony do breloka kluczy lub zaszyfrowanego pliku i
czyszczony w pliku. Jeśli `secrets.enc` nie da się odszyfrować, notka o tym mówi, a
Editora traktuje go jako niezawierający kluczy; zapisanie klucza przenosi wtedy stary plik na bok,
zamiast go nadpisywać. Plik chroni klucze przed każdym, kto kopiuje twoje
ustawienia, ale nie przed kimś, kto może odczytać cały twój folder konfiguracji jako ty. Na
współdzielonym komputerze bez breloka kluczy możesz zostawić pole Anthropic puste i
ustawić `ANTHROPIC_API_KEY` w swoim środowisku.

Klucze API AI nigdy nie są eksportowane, a [Synchronizacja ustawień](/docs/settings-sync) nigdy
ich nie przenosi, niezależnie od tego, gdzie są przechowywane. **Przywróć domyślne** zachowuje twoje klucze; zobacz
[Eksport i resetowanie](/docs/configuration#export-and-reset).

## Co opuszcza twój komputer

Akcje AI wysyłają następujące dane do wybranego dostawcy: API Anthropic,
punktu końcowego skonfigurowanego dla dostawcy lokalnego lub LM Studio,
adaptera `codex-acp` działającego na twoim komputerze dla Codex albo programu `claude`
na twoim komputerze (a od niego do Anthropic) dla Claude Code CLI. Zewnętrzni
klienci Agenta AI, w tym Claude Code CLI, wysyłają to, co ty i ich własne narzędzia im
dajecie, do własnej usługi.

- **Wygeneruj komunikat commitu** wysyła diff zmian w indeksie (`git diff --cached`).
- **Wyjaśnij** wysyła zaznaczony tekst i nazwę języka pliku.
- **Przepisz** wysyła zaznaczony tekst, nazwę języka i twoją instrukcję.
- **Napraw**, **Uprość**, **Dodaj typy**, **Przekształć**, **Dodaj dokumentację**, **Wygeneruj
  testy** i **Przejrzyj** wysyłają zaznaczony tekst i nazwę języka. Napraw wysyła też
  komunikaty serwera języka dla tych wierszy, a Wygeneruj testy nazwę
  pliku.
- **Wyjaśnij błąd** wysyła komunikat problemu i do 12 wierszy po każdej
  jego stronie albo zaznaczony tekst, gdy pod kursorem nie ma problemu.
- **Zaproponuj nazwę** wysyła nazwę pod kursorem i do 25 wierszy po każdej
  jej stronie.
- **Regex z opisu** i **Polecenie powłoki z opisu** wysyłają to, co
  wpisałeś (a dla polecenia także zwykłą powłokę twojej platformy).
- **Napisz opis pull requesta** wysyła tematy commitów gałęzi i
  jej zatwierdzony diff względem gałęzi bazowej (`git diff base...HEAD`).
- **Wyjaśnij przez AI** na karcie [Mapy projektu](/docs/project-map-code#explain-with-ai)
  wysyła kod, który pokazuje karta; **Wyjaśnij folder przez AI** wysyła
  listę zawartości folderu (do 200 nazw, bez ukrytych) i pierwsze 16 KB
  jego tekstowego README (`README`, `README.md`, `.txt`, `.rst`, `.adoc`…; plik
  binarny nazwany jak README nie jest wysyłany).
- **Omówienie przeglądu za pomocą Akcji AI** wysyła diff każdego przeglądanego pliku, łącznie do
  80 000 znaków.
- Diff zmian w indeksie lub zaznaczenie wysłane do Wyjaśnij, dłuższe niż 120 000 znaków,
  jest ucinane do tej długości. Przepisz w ogóle nie wysyła zaznaczenia przekraczającego tę
  długość.
- **Sekrety są ukrywane** przed akcjami, które tylko odczytują: komunikatem commitu,
  opisem pull requesta, Wyjaśnij, Przejrzyj, Wyjaśnij błąd, omówieniem
  przeglądu i Wyjaśnij na Mapie. Przed wysłaniem klucze, tokeny,
  hasła w adresach URL, wartości przypisane do nazw takich jak `password` lub `api_key`,
  klucz API wybranego dostawcy oraz wartości twoich zmiennych środowiskowych o nazwach
  wskazujących na sekret stają się `[REDACTED:<kind>]`, tak jak dla
  [Agenta Editora](#editora-agent). Akcje, które zastępują twój tekst (Przepisz,
  Napraw, Uprość i pozostałe), oraz Wygeneruj testy wysyłają zaznaczenie w niezmienionej postaci,
  bo ich odpowiedź jest zapisywana z powrotem.
- **Uzupełnianie w wierszu** wysyła nazwę języka i tekst wokół kursora,
  do 4000 znaków przed nim i 1000 po nim, raz na każdą przerwę w pisaniu. Pyta
  tylko wtedy, gdy kursor jest na końcu wiersza.

**Agent AI** dostaje twój prompt. Gdy **Dołączaj kontekst edytora do promptów** jest
włączone (domyślnie; `view.toggleAgentContext`), do każdego promptu dołączane są też na początku
ścieżka aktywnego pliku, wiersz kursora i pierwsze 200 znaków ewentualnego
zaznaczenia. Wszystko inne, co agent odczytuje, pobiera sam, w granicach
opisanych w [Agent AI](#ai-agent).

**Agent Editora** wysyła swoją rozmowę do dostawcy ze swojej karty: twoje
prompty, swoje odpowiedzi, `AGENTS.md` i `CLAUDE.md` projektu, z każdym
promptem opisany wyżej opis edytora (ścieżki, wiersz kursora i symbol, do
4000 znaków zaznaczenia oraz ramka wstrzymanego debugera) oraz wynik
każdego wywoływanego narzędzia: fragmenty plików projektu, konspekty, trafienia wyszukiwania,
diagnostykę i stan Git, o które poprosił, do 20 000 znaków każdy.

Tekst otwartego [zaszyfrowanego pliku](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file)
nigdy nie jest wysyłany: akcje AI go odrzucają, a kontekst edytora agenta pomija jego
zaznaczenie.

## Powiązane

Okno zbudowane wokół sesji agentów zamiast plików, z worktree,
diffem i terminalem dla każdego czatu, opisuje strona [ADE](/docs/ade).

Aby pozwolić zewnętrznemu agentowi sterować Editorą (zamiast tego, by Editora wywoływała
model), zobacz [Serwer MCP](/docs/mcp).
