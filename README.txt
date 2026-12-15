# BaseFinder (Fabric 1.21.4)

Budowanie: zainstaluj JDK 21, w tym folderze wykonaj
    gradle wrapper --gradle-version 8.12
    ./gradlew build        (Windows: gradlew.bat build)
Gotowy mod: build/libs/basefinder-1.0.0.jar -> do folderu mods razem z Fabric API 0.119.2+1.21.4.

Klawisze: klawisz > (kropka) = GUI, Right Ctrl = start/stop.

Cykl: spawn -> najblizszy portal -> nether -> najblizszy przycisk (RTP) -> inny portal -> overworld
-> kopanie schodkow w dol do Y=-20 (ESP widzi skrzynki/beczki/shulkery przez sciany)
-> brak bazy: /spawn, STOJ BEZ RUCHU ~6 s (teleport), od nowa.
Baza = 1 shulker LUB min. 5 kontenerow (konfigurowalne) w promieniu "miejsca"; baz szukamy dopiero po przejsciu portalu z nethera. Wtedy bot staje, pisze na ekranie,
na czacie i gra dzwiek, po czym SIE WYLACZA i stoi, az wlaczysz go ponownie. Gracz w promieniu 40 kratek = logout.
