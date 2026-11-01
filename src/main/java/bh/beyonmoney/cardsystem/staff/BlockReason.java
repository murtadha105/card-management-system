package bh.beyonmoney.cardsystem.staff;

/** Why a card was blocked automatically (matches the reason_category column of block_event). */
public enum BlockReason {
    WRONG_PIN,
    UNUSUAL_WITHDRAWAL_PATTERN
}
