package com.bruno.controletv.voice;

import android.speech.SpeechRecognizer;

/**
 * Mensagem amigável para cada erro do reconhecimento de voz.
 * Extraído da MainActivity na v3.6.0 sem mudar nenhum texto:
 * a Activity recebe o código do reconhecedor e mostra isto.
 * As constantes do SpeechRecognizer são valores de compilação,
 * então a lógica é testável na JVM.
 */
public final class VoiceErrorText {
    private VoiceErrorText() {}

    public static String message(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_NO_MATCH:
                return "Não entendi o que você falou. Toque no microfone e "
                        + "tente de novo, falando perto do celular. "
                        + "Ex.: \"abre o Netflix e coloca Matrix\".";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "Não ouvi nada. Toque no microfone e fale logo em seguida.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "Sem permissão do microfone. Autorize nas "
                        + "configurações do app e tente de novo.";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "O reconhecimento de voz precisa de internet neste "
                        + "celular e a rede falhou. Tente de novo.";
            case SpeechRecognizer.ERROR_AUDIO:
                return "Problema no microfone. Tente de novo.";
            default:
                return "O reconhecimento de voz falhou (código " + error
                        + "). Toque no microfone e tente de novo.";
        }
    }
}
