package com.cipherly.client.secure;

/** Where {@link SessionManager} keeps its keys; a file in the app, memory in tests. */
public interface KeyStorage {

    void save(KeyStoreContents contents);
}
