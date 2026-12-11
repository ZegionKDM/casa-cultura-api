package CasaCulturaAPI.notification.template;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class EmailContentModel {
    String bannerTitle;
    String statusBadge;
    @Builder.Default
    EmailTone tone = EmailTone.INFO;
    String recipientName;
    String introMessage;
    String highlightLabel;
    String highlightValue;
    @Singular("detailRow")
    List<EmailDetailRow> detailRows;
    String closingNote;
}
