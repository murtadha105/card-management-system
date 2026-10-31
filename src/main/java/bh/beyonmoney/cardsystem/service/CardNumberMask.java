package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.staff.RequestTeam;

/**
 * What a team may see of a card number (PCI rule from the proposal):
 * the Cards team sees the last 4 digits, the Fraud manager sees the first 6 and the last 4.
 * The full number is never stored, so nobody can see it.
 */
public final class CardNumberMask {

    private CardNumberMask() { }

    public static String forTeam(RequestTeam team, String first6, String last4) {
        if (team == RequestTeam.FRAUD_MANAGER) {
            return first6.substring(0, 4) + " " + first6.substring(4) + "•• •••• " + last4;
        }
        return "•••• " + last4;
    }
}
