package CasaCulturaAPI.feature.configuracion.entity;

import CasaCulturaAPI.shared.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "email_template_config")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmailTemplateConfig extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "template_style", nullable = false, length = 30)
    private EmailTemplateStyle templateStyle;

    @Column(name = "institution_name", nullable = false, length = 200)
    private String institutionName;

    @Column(name = "footer_legend", nullable = false, length = 600)
    private String footerLegend;

    @Column(name = "contact_info", nullable = false, length = 600)
    private String contactInfo;

    @Column(name = "copyright_text", nullable = false, length = 300)
    private String copyrightText;
}
