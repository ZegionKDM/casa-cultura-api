package CasaCulturaAPI.notification;

public interface EmailNotificationPort {
    void send(String recipient, String subject, String body);

    default void sendHtml(String recipient, String subject, String htmlBody, String plainTextFallback) {
        send(recipient, subject, plainTextFallback != null ? plainTextFallback : htmlBody);
    }
}
