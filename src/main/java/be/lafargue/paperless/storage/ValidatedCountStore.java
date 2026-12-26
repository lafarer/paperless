package be.lafargue.paperless.storage;

public interface ValidatedCountStore {

    void increment();

    int count();

    void reset();
}
