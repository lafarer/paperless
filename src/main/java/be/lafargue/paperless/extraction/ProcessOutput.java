package be.lafargue.paperless.extraction;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Lit stdout et stderr d'un processus sur des fils séparés pendant qu'on attend sa fin : un gros
 * résultat peut remplir le tampon de sortie avant la fin du processus, bloquant mutuellement
 * l'attente et la production du résultat si on ne draine pas en continu.
 */
final class ProcessOutput {

    private ProcessOutput() {
    }

    record Streams(Thread stdoutThread, Thread stderrThread, StringBuilder stdout, StringBuilder stderr) {

        String joinAndGetStdout() throws InterruptedException {
            stdoutThread.join();
            stderrThread.join();
            return stdout.toString();
        }
    }

    static Streams startDraining(Process process) {
        StringBuilder stdout = new StringBuilder();
        StringBuilder stderr = new StringBuilder();
        Thread stdoutThread = Thread.ofVirtual().start(() -> drain(process.getInputStream(), stdout));
        Thread stderrThread = Thread.ofVirtual().start(() -> drain(process.getErrorStream(), stderr));
        return new Streams(stdoutThread, stderrThread, stdout, stderr);
    }

    private static void drain(InputStream stream, StringBuilder target) {
        try {
            target.append(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // Le processus a été tué (timeout) pendant la lecture : rien à faire de plus.
        }
    }
}
