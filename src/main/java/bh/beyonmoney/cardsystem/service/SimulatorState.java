package bh.beyonmoney.cardsystem.service;

import java.util.List;

/** What the simulator page shows for the selected card. */
public record SimulatorState(
        String cardRef,
        String label,
        String status,
        int wrong,
        int limit,
        int windowMinutes,
        boolean ruleActive,
        List<String> blocks) {

    public record Option(String cardRef, String label, String status) { }
}
