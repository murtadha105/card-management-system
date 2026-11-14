package bh.beyonmoney.cardsystem.staff;

import bh.beyonmoney.cardsystem.config.UuidV7;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * A photo the customer sent in a chat. The image itself is not here: it is an encrypted file outside the database
 * (storagePath is only its random file name). The photo belongs to the chat; when the agent attaches it to a request,
 * requestId is set and the Cards team or the Fraud team can open it.
 */
@Entity
@Table(name = "chat_document")
public class ChatDocument {

    @Id
    @UuidV7
    private UUID id;

    @Column(name = "chat_id", nullable = false, updatable = false)
    private UUID chatId;

    @Column(name = "request_id")
    private UUID requestId;

    @Enumerated(EnumType.STRING)
    @Column(name = "doc_type", nullable = false)
    private DocumentType docType;

    @Column(name = "file_name", nullable = false, length = 150)
    private String fileName;

    @Column(name = "mime_type", nullable = false, length = 30)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false)
    private int sizeBytes;

    @Column(name = "storage_path", nullable = false, updatable = false)
    private String storagePath;

    @Column(name = "encryption_iv", nullable = false, updatable = false)
    private byte[] encryptionIv;

    @Column(name = "uploaded_at", insertable = false, updatable = false)
    private LocalDateTime uploadedAt;

    protected ChatDocument() { }

    public ChatDocument(UUID chatId, String fileName, String mimeType, int sizeBytes, String storagePath, byte[] encryptionIv) {
        this.chatId = chatId;
        this.docType = DocumentType.OTHER;
        this.fileName = fileName;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.storagePath = storagePath;
        this.encryptionIv = encryptionIv;
    }

    public UUID getId() { return id; }
    public UUID getChatId() { return chatId; }
    public UUID getRequestId() { return requestId; }
    public DocumentType getDocType() { return docType; }
    public String getFileName() { return fileName; }
    public String getMimeType() { return mimeType; }
    public int getSizeBytes() { return sizeBytes; }
    public String getStoragePath() { return storagePath; }
    public byte[] getEncryptionIv() { return encryptionIv; }
    public LocalDateTime getUploadedAt() { return uploadedAt; }
}
