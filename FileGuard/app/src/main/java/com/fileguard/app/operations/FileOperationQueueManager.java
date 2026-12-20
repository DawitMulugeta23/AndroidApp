package com.fileguard.app.operations;

import android.content.Context;
import android.net.Uri;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.fileguard.app.services.FileOperationService;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Singleton manager managing the centralized multi-file operation queue,
 * LiveData progress updates, per-file conflict resolution, and background execution.
 */
public class FileOperationQueueManager {

    private static final String TAG = "FileOperationQueueManager";
    private static FileOperationQueueManager instance;

    private final Context context;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ConcurrentHashMap<String, FileBatchOperation> activeOperations = new ConcurrentHashMap<>();
    private final MutableLiveData<List<FileBatchOperation>> queueLiveData = new MutableLiveData<>(new ArrayList<>());

    private FileOperationQueueManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public static synchronized FileOperationQueueManager getInstance(Context context) {
        if (instance == null) {
            instance = new FileOperationQueueManager(context);
        }
        return instance;
    }

    public LiveData<List<FileBatchOperation>> getQueueLiveData() {
        return queueLiveData;
    }

    public void enqueueOperation(FileBatchOperation operation) {
        if (operation == null) return;

        activeOperations.put(operation.getOperationId(), operation);
        notifyQueueChanged();

        executor.execute(() -> processBatchOperation(operation));
    }

    private void processBatchOperation(FileBatchOperation operation) {
        AppLogger.i(TAG, "Processing batch operation [" + operation.getOperationType() + "]: " + operation.getOperationId());
        operation.setStatus("IN_PROGRESS");
        notifyQueueChanged();

        List<Uri> sources = operation.getSourceUris();
        int total = sources.size();

        for (int i = 0; i < total; i++) {
            if ("CANCELLED".equals(operation.getStatus())) {
                AppLogger.w(TAG, "Batch operation cancelled: " + operation.getOperationId());
                notifyQueueChanged();
                return;
            }

            Uri srcUri = sources.get(i);
            try {
                String name = srcUri.getLastPathSegment() != null ? srcUri.getLastPathSegment() : "file_" + i;
                boolean success = false;

                if ("COPY".equalsIgnoreCase(operation.getOperationType())) {
                    success = FileOperationService.copyFile(context, srcUri, operation.getDestFolderUri(), name);
                } else if ("MOVE".equalsIgnoreCase(operation.getOperationType())) {
                    success = FileOperationService.moveFile(context, srcUri, operation.getDestFolderUri(), name);
                } else if ("DELETE".equalsIgnoreCase(operation.getOperationType())) {
                    success = FileOperationService.deleteFile(context, srcUri);
                }

                if (!success) {
                    operation.addError("Failed processing file: " + name);
                }
            } catch (Exception e) {
                AppLogger.e(TAG, "Error processing item in batch queue", e);
                operation.addError("Error: " + e.getMessage());
            }

            operation.setProcessedCount(i + 1);
            notifyQueueChanged();
        }

        operation.setStatus(operation.getErrorList().isEmpty() ? "COMPLETED" : "COMPLETED_WITH_ERRORS");
        notifyQueueChanged();
        AppLogger.i(TAG, "Completed batch operation: " + operation.getOperationId() + " Status: " + operation.getStatus());
    }

    public void cancelOperation(String operationId) {
        FileBatchOperation op = activeOperations.get(operationId);
        if (op != null) {
            op.setStatus("CANCELLED");
            notifyQueueChanged();
        }
    }

    private void notifyQueueChanged() {
        queueLiveData.postValue(new ArrayList<>(activeOperations.values()));
    }
}
