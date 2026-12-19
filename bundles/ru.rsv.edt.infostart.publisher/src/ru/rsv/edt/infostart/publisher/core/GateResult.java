package ru.rsv.edt.infostart.publisher.core;

/**
 * Итог проверки YAxUnit-гейта: открыт/закрыт, причина и понятное пользователю сообщение.
 */
public final class GateResult {

    private final GateStatus status;
    private final String message;
    private final TestRunRecord run;

    private GateResult(GateStatus status, String message, TestRunRecord run) {
        this.status = status;
        this.message = message;
        this.run = run;
    }

    public static GateResult open(String message, TestRunRecord run) {
        return new GateResult(GateStatus.OPEN, message, run);
    }

    public static GateResult closed(GateStatus status, String message) {
        if (status == GateStatus.OPEN) {
            throw new IllegalArgumentException("Для закрытого гейта нужна причина, отличная от OPEN.");
        }
        return new GateResult(status, message, null);
    }

    public boolean isOpen() {
        return status == GateStatus.OPEN;
    }

    public GateStatus getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }

    public TestRunRecord getRun() {
        return run;
    }

    @Override
    public String toString() {
        return status + ": " + message;
    }
}
