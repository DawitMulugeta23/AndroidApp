package com.fileguard.app.security.fileencryption;

/**
 * Pure Java state machine for the FileGuard Encryption and Decryption workflows.
 * Tracks selected source file, workflow states, duplicate-tap protection, and cancellation
 * while preserving the selected source file across dialog and destination transitions.
 *
 * Security rule: this class never holds passwords or cryptographic key material.
 */
public class CryptoWorkflowSession {

    public static final class SelectedSource {
        private final String name;
        private final String location;
        private final String uriString;
        private final String path;
        private final long sizeBytes;
        private final String mimeType;
        private final boolean directory;

        public SelectedSource(String name, String location, String uriString, String path,
                              long sizeBytes, String mimeType, boolean directory) {
            this.name = name != null ? name : "";
            this.location = location != null ? location : "";
            this.uriString = uriString != null ? uriString : "";
            this.path = path != null ? path : "";
            this.sizeBytes = Math.max(0L, sizeBytes);
            this.mimeType = mimeType != null && !mimeType.isEmpty() ? mimeType : "application/octet-stream";
            this.directory = directory;
        }

        public String getName() {
            return name;
        }

        public String getLocation() {
            return location;
        }

        public String getUriString() {
            return uriString;
        }

        public String getPath() {
            return path;
        }

        public long getSizeBytes() {
            return sizeBytes;
        }

        public String getMimeType() {
            return mimeType;
        }

        public boolean isDirectory() {
            return directory;
        }
    }

    private SelectedSource selectedSource;
    private CryptoOperationState state = CryptoOperationState.NO_FILE_SELECTED;
    private String statusMessage = "No file selected";
    private String selectedDestinationUri;
    private String selectedDestinationPath;
    private String proposedOutputFilename;

    public synchronized SelectedSource getSelectedSource() {
        return selectedSource;
    }

    public synchronized boolean hasSelectedFile() {
        return selectedSource != null && !selectedSource.isDirectory();
    }

    public synchronized CryptoOperationState getState() {
        return state;
    }

    public synchronized String getStatusMessage() {
        return statusMessage;
    }

    public synchronized String getSelectedDestinationUri() {
        return selectedDestinationUri;
    }

    public synchronized String getSelectedDestinationPath() {
        return selectedDestinationPath;
    }

    public synchronized String getProposedOutputFilename() {
        return proposedOutputFilename;
    }

    public synchronized boolean isProcessing() {
        return state == CryptoOperationState.PROCESSING;
    }

    public synchronized CryptoWorkflowHelper.ValidationResult selectSource(SelectedSource source, boolean exists, boolean canRead) {
        if (isProcessing()) {
            return new CryptoWorkflowHelper.ValidationResult(false, "An operation is already in progress.");
        }
        if (source == null) {
            return new CryptoWorkflowHelper.ValidationResult(false, "Please select a valid file.");
        }
        CryptoWorkflowHelper.ValidationResult validation = CryptoWorkflowHelper.validateSourceFileSelection(
                source.getName(), exists, source.isDirectory(), canRead
        );
        if (!validation.isValid()) {
            return validation;
        }

        this.selectedSource = source;
        this.selectedDestinationUri = null;
        this.selectedDestinationPath = null;
        this.proposedOutputFilename = null;
        this.state = CryptoOperationState.FILE_SELECTED;
        this.statusMessage = "File selected: " + source.getName();
        return validation;
    }

    public synchronized void clearSource() {
        if (isProcessing()) {
            return;
        }
        this.selectedSource = null;
        this.selectedDestinationUri = null;
        this.selectedDestinationPath = null;
        this.proposedOutputFilename = null;
        this.state = CryptoOperationState.NO_FILE_SELECTED;
        this.statusMessage = "No file selected";
    }

    /**
     * Attempts to begin the Encrypt or Decrypt flow. Rejects when no file is selected
     * or when an operation is already running or awaiting password entry.
     */
    public synchronized CryptoWorkflowHelper.ValidationResult requestOperationStart(CryptoOperationMode mode) {
        if (isProcessing()) {
            return new CryptoWorkflowHelper.ValidationResult(false, "An operation is already in progress.");
        }
        if (!hasSelectedFile()) {
            this.state = CryptoOperationState.NO_FILE_SELECTED;
            this.statusMessage = mode == CryptoOperationMode.ENCRYPT
                    ? "Please select a file to encrypt."
                    : "Please select a file to decrypt.";
            return new CryptoWorkflowHelper.ValidationResult(false, statusMessage);
        }
        this.state = CryptoOperationState.PASSWORD_DIALOG_OPEN;
        this.statusMessage = mode == CryptoOperationMode.ENCRYPT
                ? "Enter an encryption password"
                : "Enter the decryption password";
        return new CryptoWorkflowHelper.ValidationResult(true, "");
    }

    public synchronized void onPasswordConfirmed(String proposedOutputFilename) {
        if (!hasSelectedFile() || isProcessing()) {
            return;
        }
        this.proposedOutputFilename = proposedOutputFilename;
        this.state = CryptoOperationState.DESTINATION_SELECTION;
        this.statusMessage = "Select destination folder";
    }

    /**
     * Advances a decryption session from PROCESSING (Stage 1 authentication)
     * to DESTINATION_SELECTION once AES-256-GCM authentication succeeds.
     */
    public synchronized void onDecryptionAuthenticated(String proposedOutputFilename) {
        if (!hasSelectedFile()) {
            return;
        }
        this.proposedOutputFilename = proposedOutputFilename;
        this.state = CryptoOperationState.DESTINATION_SELECTION;
        this.statusMessage = "Select destination folder";
    }

    public synchronized void onDestinationSelected(String destinationUri, String destinationPath, String outputFilename) {
        if (!hasSelectedFile() || isProcessing()) {
            return;
        }
        this.selectedDestinationUri = destinationUri;
        this.selectedDestinationPath = destinationPath;
        this.proposedOutputFilename = outputFilename;
        this.state = CryptoOperationState.READY_TO_PROCESS;
        this.statusMessage = "Ready to process: " + outputFilename;
    }

    public synchronized boolean tryStartProcessing(String processingMessage) {
        if (isProcessing()) {
            return false;
        }
        this.state = CryptoOperationState.PROCESSING;
        this.statusMessage = processingMessage != null ? processingMessage : "Processing...";
        return true;
    }

    public synchronized void onCancelled(String message) {
        this.selectedDestinationUri = null;
        this.selectedDestinationPath = null;
        this.proposedOutputFilename = null;
        this.state = CryptoOperationState.CANCELLED;
        this.statusMessage = message != null && !message.isEmpty() ? message : "Operation cancelled";
    }

    /**
     * Restores the workflow back to FILE_SELECTED if a source file is still held
     * (for instance, after cancelling password/destination selection or after completing an operation).
     */
    public synchronized void resetToSelectionStateIfReady() {
        if (isProcessing()) {
            return;
        }
        if (hasSelectedFile()) {
            this.state = CryptoOperationState.FILE_SELECTED;
            this.statusMessage = "File selected: " + selectedSource.getName();
        } else {
            this.state = CryptoOperationState.NO_FILE_SELECTED;
            this.statusMessage = "No file selected";
        }
    }

    public synchronized void clearSelection() {
        this.selectedSource = null;
        this.selectedDestinationUri = null;
        this.selectedDestinationPath = null;
        this.proposedOutputFilename = null;
        this.state = CryptoOperationState.NO_FILE_SELECTED;
        this.statusMessage = "No file selected";
    }

    public synchronized void onSuccess(String message) {
        this.state = CryptoOperationState.SUCCESS;
        this.statusMessage = message != null && !message.isEmpty() ? message : "Completed successfully";
    }

    public synchronized void onFailure(String message) {
        this.state = CryptoOperationState.FAILURE;
        this.statusMessage = message != null && !message.isEmpty() ? message : "Operation failed";
    }
}
