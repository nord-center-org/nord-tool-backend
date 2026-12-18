package br.com.nord_tool_backend.form;

import lombok.Data;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Data
public class MarketingRenderForm {
    @NotBlank @Size(max = 72) private String gancho;
    @NotBlank @Size(max = 50) private String cta;
    @NotBlank @Size(max = 440) private String roteiro;
    @Pattern(regexp = "pf_dora|pm_alex") private String voz;
}
