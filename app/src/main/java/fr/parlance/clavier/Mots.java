package fr.parlance.clavier;

/**
 * Les mots de Duo dans la langue de l'invité, qui ne lit pas forcément le français. Des mots
 * courts, sans phrase à accorder ; à faire relire par quelqu'un qui parle la langue.
 */
final class Mots {
    static final int PARLER = 0, TERMINER = 1, COUPER = 2, ECOUTE = 3, TRADUCTION = 4, DUO_PARLE = 5, ATTENTE = 6,
            NOMBRE = 7;

    private Mots() {}

    static String[] de(String langue) {
        switch (langue == null ? "" : langue) {
            case "fr": return m("Parler", "Terminé", "Couper", "Je t'écoute", "Traduction…", "Duo parle", "Juste après");
            case "en": return m("Speak", "Done", "Stop", "Listening", "Translating…", "Duo is speaking", "One moment");
            case "bg": return m("Говори", "Готово", "Стоп", "Слушам", "Превеждам…", "Duo говори", "Момент");
            case "cs": return m("Mluvit", "Hotovo", "Stop", "Poslouchám", "Překládám…", "Duo mluví", "Moment");
            case "da": return m("Tal", "Færdig", "Stop", "Lytter", "Oversætter…", "Duo taler", "Et øjeblik");
            case "de": return m("Sprechen", "Fertig", "Stopp", "Ich höre zu", "Übersetze…", "Duo spricht", "Moment");
            case "el": return m("Μιλήστε", "Τέλος", "Στοπ", "Ακούω", "Μετάφραση…", "Το Duo μιλάει", "Μια στιγμή");
            case "es": return m("Hablar", "Listo", "Parar", "Te escucho", "Traduciendo…", "Duo habla", "Un momento");
            case "et": return m("Räägi", "Valmis", "Stopp", "Kuulan", "Tõlgin…", "Duo räägib", "Üks hetk");
            case "fi": return m("Puhu", "Valmis", "Seis", "Kuuntelen", "Käännän…", "Duo puhuu", "Hetki");
            case "hr": return m("Govori", "Gotovo", "Stop", "Slušam", "Prevodim…", "Duo govori", "Trenutak");
            case "hu": return m("Beszéd", "Kész", "Állj", "Figyelek", "Fordítok…", "A Duo beszél", "Egy pillanat");
            case "it": return m("Parla", "Fatto", "Stop", "Ti ascolto", "Traduco…", "Duo parla", "Un attimo");
            case "lt": return m("Kalbėti", "Baigta", "Stop", "Klausau", "Verčiu…", "Duo kalba", "Akimirką");
            case "lv": return m("Runāt", "Gatavs", "Stop", "Klausos", "Tulkoju…", "Duo runā", "Mirklīti");
            case "nl": return m("Spreken", "Klaar", "Stop", "Ik luister", "Vertalen…", "Duo spreekt", "Momentje");
            case "pl": return m("Mów", "Gotowe", "Stop", "Słucham", "Tłumaczę…", "Duo mówi", "Chwileczkę");
            case "pt": return m("Falar", "Pronto", "Parar", "A ouvir", "A traduzir…", "O Duo fala", "Um momento");
            case "ro": return m("Vorbește", "Gata", "Stop", "Te ascult", "Traduc…", "Duo vorbește", "Un moment");
            case "ru": return m("Говорить", "Готово", "Стоп", "Слушаю", "Перевожу…", "Duo говорит", "Минутку");
            case "sk": return m("Hovoriť", "Hotovo", "Stop", "Počúvam", "Prekladám…", "Duo hovorí", "Moment");
            case "sl": return m("Govori", "Končano", "Stop", "Poslušam", "Prevajam…", "Duo govori", "Trenutek");
            case "sv": return m("Prata", "Klar", "Stopp", "Lyssnar", "Översätter…", "Duo pratar", "Ett ögonblick");
            case "uk": return m("Говорити", "Готово", "Стоп", "Слухаю", "Перекладаю…", "Duo говорить", "Хвилинку");
            default: return m("🎤", "✓", "■", "●", "…", "🔊", "⏳");
        }
    }

    private static String[] m(String... s) { return s; }
}
