package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.ChatDocumentRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.ActorRole;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.ChatDocument;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The photos a customer sends in a chat (proposal FR11 and FR16).
 *
 * The customer may send photos in a chat that is open, before or after the agent checked who it is, so a photo is never
 * trusted: it must be a real JPEG or PNG picture (decoded, not judged by its name), it is saved again as a new picture
 * (this removes hidden data such as the place where it was taken), and it is kept encrypted. A chat holds at most five
 * photos of at most 2 MB.
 *
 * Who may open a photo: the agent who holds the chat (to see it and to attach it to a request), and the Cards team or
 * the Fraud team for a photo that is attached to a request of theirs. Every opening is written to the audit log.
 */
@Service
public class ChatDocumentService {

    public static final int MAX_PHOTOS_PER_CHAT = 5;
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    static final int MAX_SIDE = 6000;
    static final long MAX_PIXELS = 24_000_000L;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd MMM HH:mm");

    /** A photo as the pages show it. */
    public record DocumentView(UUID id, String name, String type, String size, String sentAt, boolean attached) { }

    /** A photo opened for download: the picture and its type. */
    public record OpenedDocument(byte[] bytes, String mimeType) { }

    private final ChatDocumentRepository documents;
    private final ChatSessionRepository chats;
    private final StaffAccountRepository staff;
    private final DocumentVault vault;
    private final AuditService audit;
    private final int keepDays;

    public ChatDocumentService(ChatDocumentRepository documents,
                               ChatSessionRepository chats,
                               StaffAccountRepository staff,
                               DocumentVault vault,
                               AuditService audit,
                               @Value("${app.documents.keep-days:30}") int keepDays) {
        this.documents = documents;
        this.chats = chats;
        this.staff = staff;
        this.vault = vault;
        this.audit = audit;
        this.keepDays = keepDays;
    }

    // ------------------------------------------------------------------ the customer sends a photo

    /** Saves one photo of the chat, or says why it was refused. */
    @Transactional
    public DocumentView upload(ChatSession chat, byte[] sent) {
        if (chat.getStatus() == ChatStatus.ENDED) {
            throw new IllegalArgumentException("This chat has ended, so photos can no longer be sent");
        }
        if (sent == null || sent.length == 0) {
            throw new IllegalArgumentException("Choose a photo to send");
        }
        if (sent.length > MAX_BYTES) {
            throw new IllegalArgumentException("The photo is too big. The limit is 2 MB");
        }
        // Two uploads sent at the same moment wait for each other here, so the limit cannot be passed.
        chats.lockById(chat.getId());
        if (documents.countByChatId(chat.getId()) >= MAX_PHOTOS_PER_CHAT) {
            throw new IllegalArgumentException("You can send up to " + MAX_PHOTOS_PER_CHAT + " photos in one chat");
        }
        Clean clean = clean(sent);
        // The stored picture is saved again, so its size is checked once more.
        if (clean.bytes().length > MAX_BYTES) {
            throw new IllegalArgumentException("The photo is too big. The limit is 2 MB");
        }
        DocumentVault.Stored stored = vault.save(clean.bytes());
        ChatDocument saved;
        try {
            long number = documents.countByChatId(chat.getId()) + 1;
            saved = documents.saveAndFlush(new ChatDocument(chat.getId(), "photo-" + number + "." + clean.extension(),
                    clean.mimeType(), clean.bytes().length, stored.fileName(), stored.iv()));
        } catch (RuntimeException e) {
            vault.delete(stored.fileName());
            throw e;
        }
        audit.log(null, ActorRole.SYSTEM, AuditAction.DOCUMENT_UPLOADED,
                "The customer sent a photo in chat " + chat.getChatNumber() + " (" + clean.mimeType() + ", "
                        + kilobytes(clean.bytes().length) + ")",
                AuditContext.of(chat.getCustomerId(), null, null, chat.getId()));
        return view(saved);
    }

    private record Clean(byte[] bytes, String mimeType, String extension) { }

    /** A real JPEG or PNG picture, saved again as a new one. Anything else is refused. */
    static Clean clean(byte[] sent) {
        boolean jpeg = sent.length > 3 && (sent[0] & 0xFF) == 0xFF && (sent[1] & 0xFF) == 0xD8 && (sent[2] & 0xFF) == 0xFF;
        boolean png = sent.length > 8 && (sent[0] & 0xFF) == 0x89 && sent[1] == 'P' && sent[2] == 'N' && sent[3] == 'G'
                && sent[4] == 0x0D && sent[5] == 0x0A && sent[6] == 0x1A && sent[7] == 0x0A;
        if (!jpeg && !png) {
            throw new IllegalArgumentException("Only JPG and PNG photos can be sent");
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(sent))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("This file is not a photo");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                // Checked before the picture is opened: a tiny file can describe a huge picture.
                if (width <= 0 || height <= 0 || width > MAX_SIDE || height > MAX_SIDE
                        || (long) width * height > MAX_PIXELS) {
                    throw new IllegalArgumentException("The photo is too large in size. Send a smaller picture");
                }
                BufferedImage image = reader.read(0);
                if (image == null) {
                    throw new IllegalArgumentException("This file is not a photo");
                }
                return reencode(image, jpeg);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof IllegalArgumentException illegal) {
                throw illegal;
            }
            throw new IllegalArgumentException("This file is not a photo");
        }
    }

    private static Clean reencode(BufferedImage image, boolean jpeg) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (jpeg) {
            // JPEG has no transparency: draw on white first.
            BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = rgb.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
            g.drawImage(image, 0, 0, null);
            g.dispose();
            if (!ImageIO.write(rgb, "jpg", out)) {
                throw new IOException("no JPEG writer");
            }
            return new Clean(out.toByteArray(), "image/jpeg", "jpg");
        }
        if (!ImageIO.write(image, "png", out)) {
            throw new IOException("no PNG writer");
        }
        return new Clean(out.toByteArray(), "image/png", "png");
    }

    /** The customer opens a photo of their own chat (not audited: it is their own photo). */
    @Transactional(readOnly = true)
    public Optional<OpenedDocument> openForCustomer(ChatSession chat, UUID documentId) {
        return documents.findById(documentId)
                .filter(d -> d.getChatId().equals(chat.getId()))
                .map(d -> new OpenedDocument(vault.read(d.getStoragePath(), d.getEncryptionIv()), d.getMimeType()));
    }

    // ------------------------------------------------------------------ the agent sees and attaches

    /** The photos of a chat, for the agent who holds it. Empty for anyone else. */
    @Transactional(readOnly = true)
    public List<DocumentView> forChat(String chatNumber, String agentEmail) {
        return ownChat(chatNumber, agentEmail)
                .map(chat -> documents.findByChatIdOrderByUploadedAtAscIdAsc(chat.getId()).stream().map(this::view).toList())
                .orElse(List.of());
    }

    /** Opens a photo of a chat for the agent who holds it. */
    @Transactional
    public Optional<OpenedDocument> openForAgent(String chatNumber, String agentEmail, UUID documentId) {
        StaffAccount agent = staff.findByEmail(agentEmail).orElse(null);
        ChatSession chat = ownChat(chatNumber, agentEmail).orElse(null);
        if (agent == null || chat == null) {
            return Optional.empty();
        }
        return documents.findById(documentId)
                .filter(d -> d.getChatId().equals(chat.getId()))
                .map(d -> opened(d, agent, "Opened a photo of chat " + chat.getChatNumber(), chat.getCustomerId(), d.getRequestId(), chat.getId()));
    }

    /**
     * Attaches the chosen photos of this chat to the request the agent has just made. Photos of another chat, and
     * photos already attached, are skipped. Returns how many were attached.
     */
    @Transactional
    public int attach(String chatNumber, String agentEmail, UUID requestId, List<UUID> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) {
            return 0;
        }
        StaffAccount agent = staff.findByEmail(agentEmail).orElse(null);
        ChatSession chat = ownChat(chatNumber, agentEmail).orElse(null);
        if (agent == null || chat == null) {
            return 0;
        }
        int attached = 0;
        for (UUID id : documentIds.stream().distinct().limit(MAX_PHOTOS_PER_CHAT).toList()) {
            attached += documents.attach(id, chat.getId(), requestId);
        }
        if (attached > 0) {
            audit.logAs(agent, AuditAction.DOCUMENT_ATTACHED,
                    "Attached " + attached + (attached == 1 ? " photo" : " photos") + " of chat " + chat.getChatNumber() + " to a request",
                    AuditContext.of(chat.getCustomerId(), null, requestId, chat.getId()));
        }
        return attached;
    }

    // ------------------------------------------------------------------ the team sees what is attached

    /** The photos attached to a request. */
    @Transactional(readOnly = true)
    public List<DocumentView> forRequest(UUID requestId) {
        return documents.findByRequestIdOrderByUploadedAtAscIdAsc(requestId).stream().map(this::view).toList();
    }

    /** Opens a photo that is attached to this request, for a member of the team that owns it. */
    @Transactional
    public Optional<OpenedDocument> openForTeam(UUID requestId, UUID customerId, UUID chatId, String staffEmail, UUID documentId) {
        StaffAccount member = staff.findByEmail(staffEmail).orElse(null);
        if (member == null) {
            return Optional.empty();
        }
        return documents.findById(documentId)
                .filter(d -> requestId.equals(d.getRequestId()))
                .map(d -> opened(d, member, "Opened a photo attached to a request", customerId, requestId, chatId));
    }

    private OpenedDocument opened(ChatDocument d, StaffAccount who, String what, UUID customerId, UUID requestId, UUID chatId) {
        byte[] bytes = vault.read(d.getStoragePath(), d.getEncryptionIv());
        audit.logAs(who, AuditAction.DOCUMENT_VIEWED, what + " (" + d.getFileName() + ")",
                AuditContext.of(customerId, null, requestId, chatId));
        return new OpenedDocument(bytes, d.getMimeType());
    }

    // ------------------------------------------------------------------ keeping time

    /** Deletes the photos older than the keeping time (default 30 days): the file and the row. Returns how many. */
    @Transactional
    public int deleteOld() {
        List<ChatDocument> old = documents.findByUploadedAtBefore(LocalDateTime.now().minusDays(keepDays));
        for (ChatDocument d : old) {
            vault.delete(d.getStoragePath());
            documents.delete(d);
        }
        if (!old.isEmpty()) {
            audit.log(null, ActorRole.SYSTEM, AuditAction.DOCUMENT_DELETED,
                    "Deleted " + old.size() + " customer photos older than " + keepDays + " days");
        }
        return old.size();
    }

    // ------------------------------------------------------------------ helpers

    private Optional<ChatSession> ownChat(String chatNumber, String agentEmail) {
        StaffAccount agent = staff.findByEmail(agentEmail).orElse(null);
        if (agent == null) {
            return Optional.empty();
        }
        return chats.findByChatNumber(chatNumber).filter(chat -> agent.getId().equals(chat.getAgentId()));
    }

    private DocumentView view(ChatDocument d) {
        return new DocumentView(d.getId(), d.getFileName(), d.getMimeType(), kilobytes(d.getSizeBytes()),
                d.getUploadedAt() == null ? "" : d.getUploadedAt().format(TIME), d.getRequestId() != null);
    }

    private static String kilobytes(int bytes) {
        return Math.max(1, Math.round(bytes / 1024f)) + " KB";
    }
}
