package bh.beyonmoney.cardsystem.service;

public record VerificationFacts(
        String customerRef,
        String fullName,
        String dateOfBirth,
        String address,
        String email,
        String lastTransaction,
        String mobile) {
}