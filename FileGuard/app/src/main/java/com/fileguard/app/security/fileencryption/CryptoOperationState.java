package com.fileguard.app.security.fileencryption;

/**
 * Explicit lifecycle states for encryption and decryption operations.
 */
public enum CryptoOperationState {
    NO_FILE_SELECTED,
    FILE_SELECTED,
    PASSWORD_DIALOG_OPEN,
    DESTINATION_SELECTION,
    READY_TO_PROCESS,
    PROCESSING,
    SUCCESS,
    FAILURE,
    CANCELLED
}
