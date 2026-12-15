---
title: Aktywność
description: "Karta Aktywność: co uruchamia Editora i ile to kosztuje — jej własna pamięć i CPU, uruchomione przez nią programy, praca w tle i czas wtyczek — oraz jak je zatrzymać, uruchomić ponownie lub anulować."
source: f0abc598c7d3
---

**`View: Activity`** (**Widok: Aktywność**, w menu Narzędzia, obok Doctor, oraz w
palecie poleceń) otwiera kartę, która pokazuje, co Editora uruchamia w tej chwili
i ile kosztuje każda część. Otwiera ją też kliknięcie wskaźnika zajętości na
pasku stanu.

Używaj jej, gdy Editora działa wolno, wentylatory przyspieszają albo serwer języka
wydaje się zawieszony: pokazuje, czy kosztem jest sama Editora, serwer języka
ponownie indeksujący projekt, budowanie, program w terminalu czy wtyczka.
[Doctor](/docs/doctor) odpowiada na inne pytanie — czy twoje narzędzia są
zainstalowane i skonfigurowane.

Karta odświeża się co 2 sekundy, dopóki to na nią patrzysz. Gdy jest zamknięta,
schowana za inną kartą albo jej okno jest zminimalizowane, niczego nie mierzy.

![Karta Aktywność: u góry karty CPU, Pamięć, Sterta, opóźnienie wątku UI, odśmiecanie pamięci, wątki i bufory, pierwsze trzy nad linią z ich ostatnich dwóch minut; przyciski Zatrzymaj, Uruchom ponownie, Anuluj zadanie i Kopiuj raport; lista pokazuje Programy uruchomione przez Editorę z samą Editorą i bashem terminala, rozwiniętym do uruchomionego przez niego sleep 600, każdy z ikoną, PID, CPU, pamięcią i czasem, z paskiem w kolumnach CPU i Pamięć; poniżej panel Terminal uruchamia sleep 600](/screenshots/docs/activity.png "Aktywność z otwartym terminalem: bash wlicza uruchomiony przez siebie sleep i rozwija się, aby go pokazać.")

## Wartości u góry

Każda wartość to osobna karta. Karty **CPU**, **Pamięć** i **Opóźnienie wątku UI**
rysują obok liczby swoje ostatnie dwie minuty, więc wzrost lub skok widać na
pierwszy rzut oka; karta **Sterta** pokazuje pasek jej zapełnienia.

- **CPU** — jak bardzo zajęta jest Editora, jako procent jednego rdzenia (200 %
  oznacza pracę dwóch rdzeni).
- **Pamięć** — cała pamięć zajmowana przez proces Editory (sterta oraz środowisko
  uruchomieniowe Java, potok graficzny i biblioteki natywne).
- **Sterta** — pamięć używana przez kod Java Editory, w odniesieniu do
  maksimum, jakie może wykorzystać.
- **Opóźnienie wątku UI** — jak późno odpowiada interfejs użytkownika, a pod
  spodem najgorsze opóźnienie z ostatnich 10 sekund. Kilka milisekund to norma;
  opóźnienie, które da się odczuć, widać tu jako setki. **Kopiuj raport** podaje
  też najdłuższe od otwarcia karty.
- **Odśmiecanie pamięci** — czas poświęcony na zwalnianie pamięci w ostatniej
  minucie. Sekundy w tym miejscu zwykle oznaczają, że sterta jest prawie pełna.
- **Wątki** i **Bufory** — liczba wątków i pamięć poza stertą (w ten sposób
  odczytywany jest z dysku indeks wyszukiwania).

Karta robi się bursztynowa, gdy jej wartość warto sprawdzić, i czerwona, gdy
oznacza problem: opóźnienie wątku UI wynoszące 100 ms (czerwona przy pół
sekundy) w ostatnich 10 sekundach, sterta zapełniona w 85 % (czerwona przy
95 %) albo sekunda odśmiecania pamięci w ostatniej minucie (czerwona przy pięciu).

## Twoja uwaga w tym tygodniu

Gdy już korzystasz z ADE, rząd kart pod wartościami liczy, ile twojej uwagi
zajęły w tym tygodniu jego sesje, a pod każdą liczbą widać wynik z zeszłego
tygodnia:

- **Pytały Cię** — ile razy sesja zatrzymała się, aby o coś cię zapytać:
  o uprawnienie, z pytaniem albo z planem do zatwierdzenia.
- **Czekały na Ciebie** — łączny czas, przez jaki sesje czekały na te odpowiedzi.
- **Zatrzymane tury** i **Przewinięcia** — tury zatrzymane przez ciebie w trakcie
  działania oraz przypadki, gdy przewinąłeś sesję do wcześniejszego polecenia.
- **Niezweryfikowane** — tury, które zmieniły kod i nie uruchomiły po tym żadnego
  sprawdzenia.
- **Wyglądały na zablokowane** — tury, które kręciły się w kółko.

Im mniej, tym lepiej: ta sama praca wymaga od ciebie mniej. Liczby są
przechowywane tylko na tym komputerze, w jednym małym pliku na tydzień w folderze
`attention` w folderze ustawień Editory, i nic nie jest nigdzie wysyłane. Pliki
starsze niż 26 tygodni są usuwane.

## Lista

**Programy uruchomione przez Editorę** zawiera samą Editorę i każdy program, który
uruchamia: serwery języka, adaptery debugowania, powłoki terminala, konfiguracje
uruchamiania, budowania, agentów i obserwatory plików. Każdy wiersz pokazuje
rodzaj programu i jego folder projektu, a także CPU, pamięć i czas działania.
Ikona mówi, jakiego rodzaju programem jest każdy wiersz, a pasek w kolumnach CPU
i Pamięć pokazuje, które wiersze kosztują najwięcej.
Wiersz wlicza programy, które z kolei sam uruchomił (jdtls to na przykład skrypt,
który uruchamia Javę); rozwiń go, aby je zobaczyć.

**Nieśledzone przez Editorę** pojawia się tylko wtedy, gdy Editora ma proces
potomny, którego nie uruchomiła przez swój rejestr procesów. Takie procesy nie
są zatrzymywane, gdy Editora kończy działanie. Jeśli któryś pozostaje na liście,
zgłoś go, używając **Kopiuj raport**.

**Na innych komputerach** zawiera programy działające przez SSH, w kontenerze lub
w WSL. Nie mają wartości CPU ani pamięci.

**Praca w tle** zawiera to, co każde okno robi w tle — wyszukiwanie, instalację,
listę zadań Gradle — wraz z czasem trwania.

**Wtyczki** zawiera każdą działającą wtyczkę z liczbą jej wywołań zmierzonych
przez Editorę, najwolniejszym z nich, łącznym czasem i ewentualnymi
niepowodzeniami. Wtyczki współdzielą pamięć Editory, więc można pokazać tylko ich
czas, a nie pamięć. Pomiar zaczyna się przy pierwszym otwarciu karty.

## Działania na wierszu

Zaznacz wiersz, a potem użyj przycisków nad listą, jego menu kontekstowego lub
palety poleceń:

| Działanie | Polecenie | Dotyczy |
| --- | --- | --- |
| **Zatrzymaj** | `activity.stopSelected` | Programu uruchomionego przez Editorę wraz z programami, które sam uruchomił. Terminale, uruchomienia, budowania i agenci najpierw pytają, bo ich zatrzymanie może spowodować utratę pracy. |
| **Uruchom ponownie** | `activity.restartSelected` | Serwera języka. |
| **Anuluj zadanie** | `activity.cancelSelected` | Pracy w tle, którą można anulować. |
| **Kopiuj wiersz poleceń** | `activity.copyCommandLine` | Dowolnego procesu. |
| **Kopiuj raport** | `activity.copyReport` | Całej karty, jako tekstu do zgłoszenia błędu. |

![Pytanie o zatrzymanie nad kartą Aktywność, z zaznaczonym bashem: Zatrzymać „bash” i uruchomione przez niego programy? Wszystko, czego nie zapisał, zostanie utracone. Anuluj i czerwony przycisk Zatrzymaj](/screenshots/docs/activity-stop.png "Zatrzymaj na terminalu najpierw pyta; Anuluj pozostawia go uruchomionym.")
