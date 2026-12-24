package fr.parlance.clavier;

/** Description commune du pack Whisper Tiny multilingue et de sa révision. */
public final class PackVocal {
    private PackVocal() {}
    private static final String BASE =
            "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/resolve/65176e2deb88badc814a94058666cadccc29b61c/";
    public static final String[] FICHIERS = {
        "tiny-encoder.int8.onnx", "tiny-decoder.int8.onnx", "tiny-tokens.txt"
    };
    public static final String[] URLS = {
        BASE + FICHIERS[0], BASE + FICHIERS[1], BASE + FICHIERS[2]
    };
    public static final long[] TAILLES = {12937772L, 89855401L, 816730L};
    public static final String[] SHA256 = {
        "d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434",
        "d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925",
        "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"
    };
    // all_language_codes de l’encodeur, classés selon all_language_tokens.
    public static final String[] LANGUES = {
        "en","zh","de","es","ru","ko","fr","ja","pt","tr","pl","ca","nl","ar","sv","it","id","hi","fi","vi",
        "he","uk","el","ms","cs","ro","da","hu","ta","no","th","ur","hr","bg","lt","la","mi","ml","cy","sk",
        "te","fa","lv","bn","sr","az","sl","kn","et","mk","br","eu","is","hy","ne","mn","bs","kk","sq","sw",
        "gl","mr","pa","si","km","sn","yo","so","af","oc","ka","be","tg","sd","gu","am","yi","lo","uz","fo",
        "ht","ps","tk","nn","mt","sa","lb","my","bo","tl","mg","as","tt","haw","ln","ha","ba","jw","su"
    };
}
