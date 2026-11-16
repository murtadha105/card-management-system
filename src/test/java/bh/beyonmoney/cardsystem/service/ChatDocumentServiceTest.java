package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.ChatDocumentRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.ActorRole;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.ChatDocument;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Photos in a chat: only real JPEG and PNG pictures are kept, saved again as new pictures, encrypted; at most three
 * per chat; the agent who holds the chat and the team that owns the request are the only ones who open them.
 */
class ChatDocumentServiceTest {

    private static final byte[] KEY = new byte[32];

    static {
        Arrays.fill(KEY, (byte) 5);
    }

    private ChatDocumentRepository documents;
    private ChatSessionRepository chats;
    private StaffAccountRepository staff;
    private AuditService audit;
    private DocumentVault vault;
    private ChatDocumentService service;
    private ChatSession chat;
    private StaffAccount agent;

    @BeforeEach
    void build(@TempDir Path folder) {
        documents = mock(ChatDocumentRepository.class);
        chats = mock(ChatSessionRepository.class);
        staff = mock(StaffAccountRepository.class);
        audit = mock(AuditService.class);
        vault = new DocumentVault(folder, KEY);
        service = new ChatDocumentService(documents, chats, staff, vault, audit, 30);

        chat = mock(ChatSession.class);
        when(chat.getId()).thenReturn(uid(1));
        when(chat.getChatNumber()).thenReturn("CHT-1");
        when(chat.getCustomerId()).thenReturn(uid(5));
        when(chat.getStatus()).thenReturn(ChatStatus.ACTIVE);
        when(chat.getAgentId()).thenReturn(uid(2));
        when(chats.findByChatNumber("CHT-1")).thenReturn(Optional.of(chat));

        agent = mock(StaffAccount.class);
        when(agent.getId()).thenReturn(uid(2));
        when(staff.findByEmail("agent@x")).thenReturn(Optional.of(agent));

        when(documents.countByChatId(uid(1))).thenReturn(0L);
        when(documents.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    private static byte[] picture(String format) throws Exception {
        BufferedImage image = new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, format, out);
        return out.toByteArray();
    }

    private static void set(ChatDocument d, String field, Object value) throws Exception {
        Field f = ChatDocument.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(d, value);
    }

    private ChatDocument saved(UUID id, UUID chatId, UUID requestId, byte[] stored) throws Exception {
        DocumentVault.Stored s = vault.save(stored);
        ChatDocument d = new ChatDocument(chatId, "photo-1.png", "image/png", stored.length, s.fileName(), s.iv());
        set(d, "id", id);
        set(d, "requestId", requestId);
        return d;
    }

    // ------------------------------------------------------------------ sending

    @Test
    @DisplayName("A PNG is accepted, kept encrypted, and the upload is audited")
    void pngIsAccepted() throws Exception {
        ChatDocumentService.DocumentView view = service.upload(chat, picture("png"));

        assertEquals("image/png", view.type());
        verify(documents).saveAndFlush(any(ChatDocument.class));
        verify(audit).log(eq(null), eq(ActorRole.SYSTEM), eq(AuditAction.DOCUMENT_UPLOADED), contains("CHT-1"), any());
    }

    @Test
    @DisplayName("A JPEG is saved again as a new picture, not as the file that was sent")
    void jpegIsReencoded() throws Exception {
        byte[] sent = picture("jpg");

        ChatDocumentService.DocumentView view = service.upload(chat, sent);

        assertEquals("image/jpeg", view.type());
        org.mockito.ArgumentCaptor<ChatDocument> saved = org.mockito.ArgumentCaptor.forClass(ChatDocument.class);
        verify(documents).saveAndFlush(saved.capture());
        byte[] keptBytes = vault.read(saved.getValue().getStoragePath(), saved.getValue().getEncryptionIv());
        assertEquals((byte) 0xFF, keptBytes[0]);
        assertEquals((byte) 0xD8, keptBytes[1]);
        assertTrue(saved.getValue().getFileName().startsWith("photo-"), "the name the customer used is not kept");
    }

    @Test
    @DisplayName("A text file, even with an image name, is refused")
    void textFileIsRefused() {
        byte[] text = "hello, I am not a picture".getBytes(StandardCharsets.UTF_8);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.upload(chat, text));

        assertTrue(e.getMessage().contains("Only JPG and PNG"), e.getMessage());
        verify(documents, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("The first bytes of a PNG followed by garbage are not a photo")
    void brokenPictureIsRefused() {
        byte[] fake = new byte[200];
        byte[] header = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(header, 0, fake, 0, header.length);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.upload(chat, fake));

        assertTrue(e.getMessage().contains("not a photo"), e.getMessage());
        verify(documents, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("A file above 2 MB, an empty file and a photo above the limit are refused")
    void limits() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> service.upload(chat, new byte[ChatDocumentService.MAX_BYTES + 1]));
        assertThrows(IllegalArgumentException.class, () -> service.upload(chat, new byte[0]));

        when(documents.countByChatId(uid(1))).thenReturn((long) ChatDocumentService.MAX_PHOTOS_PER_CHAT);
        IllegalArgumentException fourth = assertThrows(IllegalArgumentException.class, () -> service.upload(chat, picture("png")));
        assertTrue(fourth.getMessage().contains("up to " + ChatDocumentService.MAX_PHOTOS_PER_CHAT + " photos"), fourth.getMessage());
    }

    @Test
    @DisplayName("A chat that has ended takes no more photos")
    void endedChat() throws Exception {
        when(chat.getStatus()).thenReturn(ChatStatus.ENDED);

        assertThrows(IllegalArgumentException.class, () -> service.upload(chat, picture("png")));
    }

    // ------------------------------------------------------------------ opening

    @Test
    @DisplayName("The agent who holds the chat opens its photo and the opening is audited; another agent cannot")
    void agentOpensOnlyOwnChat() throws Exception {
        byte[] photo = picture("png");
        ChatDocument d = saved(uid(9), uid(1), null, photo);
        when(documents.findById(uid(9))).thenReturn(Optional.of(d));

        Optional<ChatDocumentService.OpenedDocument> opened = service.openForAgent("CHT-1", "agent@x", uid(9));

        assertTrue(opened.isPresent());
        assertArrayEquals(photo, opened.get().bytes());
        verify(audit).logAs(eq(agent), eq(AuditAction.DOCUMENT_VIEWED), contains("CHT-1"), any());

        StaffAccount other = mock(StaffAccount.class);
        when(other.getId()).thenReturn(uid(3));
        when(staff.findByEmail("other@x")).thenReturn(Optional.of(other));
        assertTrue(service.openForAgent("CHT-1", "other@x", uid(9)).isEmpty(), "not the agent of this chat");
        assertTrue(service.forChat("CHT-1", "other@x").isEmpty());
    }

    @Test
    @DisplayName("A photo of another chat cannot be opened through this chat")
    void photoOfAnotherChat() throws Exception {
        ChatDocument d = saved(uid(9), uid(77), null, picture("png"));
        when(documents.findById(uid(9))).thenReturn(Optional.of(d));

        assertTrue(service.openForAgent("CHT-1", "agent@x", uid(9)).isEmpty());
    }

    @Test
    @DisplayName("A team opens only a photo attached to its own request")
    void teamOpensOnlyAttachedPhotos() throws Exception {
        StaffAccount member = mock(StaffAccount.class);
        when(staff.findByEmail("cards@x")).thenReturn(Optional.of(member));
        ChatDocument attached = saved(uid(9), uid(1), uid(50), picture("png"));
        ChatDocument notAttached = saved(uid(10), uid(1), null, picture("png"));
        ChatDocument otherRequest = saved(uid(11), uid(1), uid(51), picture("png"));
        when(documents.findById(uid(9))).thenReturn(Optional.of(attached));
        when(documents.findById(uid(10))).thenReturn(Optional.of(notAttached));
        when(documents.findById(uid(11))).thenReturn(Optional.of(otherRequest));

        assertTrue(service.openForTeam(uid(50), uid(5), uid(1), "cards@x", uid(9)).isPresent());
        assertTrue(service.openForTeam(uid(50), uid(5), uid(1), "cards@x", uid(10)).isEmpty(), "not attached to any request");
        assertTrue(service.openForTeam(uid(50), uid(5), uid(1), "cards@x", uid(11)).isEmpty(), "attached to a different request");
        verify(audit).logAs(eq(member), eq(AuditAction.DOCUMENT_VIEWED), anyString(), any());
    }

    // ------------------------------------------------------------------ attaching

    @Test
    @DisplayName("The agent attaches photos of the chat he holds; the attachment is audited")
    void attach() {
        when(documents.attach(uid(9), uid(1), uid(50))).thenReturn(1);
        when(documents.attach(uid(10), uid(1), uid(50))).thenReturn(0);   // already attached or from another chat

        int attached = service.attach("CHT-1", "agent@x", uid(50), List.of(uid(9), uid(10)));

        assertEquals(1, attached);
        verify(audit).logAs(eq(agent), eq(AuditAction.DOCUMENT_ATTACHED), contains("Attached 1 photo"), any());
    }

    @Test
    @DisplayName("Nothing is attached from a chat the agent does not hold, or with no choice")
    void attachRefused() {
        assertEquals(0, service.attach("CHT-1", "agent@x", uid(50), List.of()));
        assertEquals(0, service.attach("CHT-1", "agent@x", uid(50), null));
        assertEquals(0, service.attach("CHT-1", "nobody@x", uid(50), List.of(uid(9))));
        verify(documents, never()).attach(any(), any(), any());
    }

    // ------------------------------------------------------------------ keeping time

    @Test
    @DisplayName("Photos older than the keeping time are deleted: the file and the row")
    void oldPhotosAreDeleted(@TempDir Path folder) throws Exception {
        byte[] photo = picture("png");
        ChatDocument old = saved(uid(9), uid(1), null, photo);
        when(documents.findByUploadedAtBefore(any())).thenReturn(List.of(old));
        Path file = vault.directory().resolve(old.getStoragePath());
        assertTrue(Files.exists(file));

        int deleted = service.deleteOld();

        assertEquals(1, deleted);
        assertFalse(Files.exists(file), "the encrypted file is gone");
        verify(documents).delete(old);
        verify(audit).log(eq(null), eq(ActorRole.SYSTEM), eq(AuditAction.DOCUMENT_DELETED), contains("1"));
    }

    // ------------------------------------------------------------------ the customer sees their own photo

    @Test
    @DisplayName("The customer opens a photo of their own chat, and not a photo of another chat")
    void customerOpensOnlyOwnChatPhotos() throws Exception {
        byte[] photo = picture("png");
        ChatDocument own = saved(uid(9), uid(1), null, photo);
        ChatDocument foreign = saved(uid(10), uid(77), null, photo);
        when(documents.findById(uid(9))).thenReturn(Optional.of(own));
        when(documents.findById(uid(10))).thenReturn(Optional.of(foreign));

        assertArrayEquals(photo, service.openForCustomer(chat, uid(9)).orElseThrow().bytes());
        assertTrue(service.openForCustomer(chat, uid(10)).isEmpty());
        assertTrue(service.openForCustomer(chat, uid(99)).isEmpty());
    }

    @Test
    @DisplayName("The chat is locked before the photos are counted, so two uploads at once cannot pass the limit")
    void chatIsLockedBeforeCounting() throws Exception {
        service.upload(chat, picture("png"));

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(chats, documents);
        order.verify(chats).lockById(uid(1));
        order.verify(documents, org.mockito.Mockito.atLeastOnce()).countByChatId(uid(1));
    }
}
