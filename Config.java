package pl.basefinder;

/** Ustawienia moda (zmieniane w GUI). */
public final class Config {
    public static boolean esp = true;
    public static boolean humanize = true;       // ruchy "ludzkie" (plynna rotacja, pauzy, losowe opoznienia)
    public static boolean autoPlace = true;      // stawianie blokow (zalewanie lawy/wody, podloga)
    public static boolean sound = true;
    public static boolean logoutOnPlayer = true;
    public static boolean countDoubleOnce = true; // duza skrzynia = 1 skrzynia

    public static int minChests = 5;             // min. liczba skrzynek/shulkerow w jednym miejscu
    public static int clusterRadius = 8;         // max odleglosc miedzy kontenerami w jednym "miejscu"
    public static int playerRadius = 40;         // promien wykrywania graczy -> logout
    public static int minY = -20;                // na tej wysokosci przestajemy kopac i robimy /spawn
    public static int spawnStandTicks = 125;     // po /spawn stoimy bez ruchu ~6 s (120 tickow + zapas), zeby teleport zadzialal
    public static int spawnIgnore = 150;         // ignoruj skrzynki w tym promieniu od spawnu (spawn serwera)

    private Config() {}
}
