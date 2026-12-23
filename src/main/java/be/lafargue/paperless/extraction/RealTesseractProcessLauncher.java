package be.lafargue.paperless.extraction;

import java.io.IOException;
import java.util.List;

class RealTesseractProcessLauncher implements TesseractProcessLauncher {

    @Override
    public Process launch(List<String> command) throws IOException {
        return new ProcessBuilder(command).start();
    }
}
