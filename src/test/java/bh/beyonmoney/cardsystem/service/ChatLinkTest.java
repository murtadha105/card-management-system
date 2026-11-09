package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.Customer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A chat is linked to the customer record by the CPR alone; the mobile number is checked by the agent. */
class ChatLinkTest {

    private CustomerRepository customers;
    private ChatSessionRepository chats;
    private ChatService service;

    @BeforeEach
    void setUp() {
        customers = mock(CustomerRepository.class);
        chats = mock(ChatSessionRepository.class);
        when(chats.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        service = new ChatService(chats, customers, mock(AuditService.class), mock(StaffAccountRepository.class), new ChatAccess());
    }

    private ChatSession startedChat() {
        ArgumentCaptor<ChatSession> saved = ArgumentCaptor.forClass(ChatSession.class);
        verify(chats).saveAndFlush(saved.capture());
        return saved.getValue();
    }

    @Test
    @DisplayName("The CPR matches but the customer typed another mobile number: the chat is still linked to the record")
    void linkedByCprEvenWithAnotherMobile() {
        Customer customer = mock(Customer.class);
        when(customer.getId()).thenReturn(uid(77));
        when(customer.getMobile()).thenReturn("33112233");
        when(customers.findByCpr("900101010")).thenReturn(Optional.of(customer));

        service.start("Ali Hasan", "900101010", "33998877", "Card");

        ChatSession chat = startedChat();
        assertTrue(chat.isRecordFound());
        assertEquals(uid(77), chat.getCustomerId());
        assertEquals("33998877", chat.getTypedPhone());
    }

    @Test
    @DisplayName("The CPR is not in the system: the chat starts but has no record")
    void noRecordWhenTheCprIsUnknown() {
        when(customers.findByCpr("900101010")).thenReturn(Optional.empty());

        service.start("Ali Hasan", "900101010", "33112233", null);

        ChatSession chat = startedChat();
        assertFalse(chat.isRecordFound());
    }
}
