package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.ProvedorEmailService;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

/** Envio pelo SMTP configurado em spring.mail (hoje, o de sempre). Sem NORD_MAIL_USERNAME, fica desligado. */
@Service
@ConditionalOnProperty(prefix = "nord-tool.email", name = "provedor", havingValue = "SMTP", matchIfMissing = true)
public class ProvedorEmailSmtpServiceImpl implements ProvedorEmailService {

    static final ClassPathResource LOGO = new ClassPathResource("templates/email/logo.png");
    private final ObjectProvider<JavaMailSender> sender;
    private final String usuario;
    private final String remetente;

    public ProvedorEmailSmtpServiceImpl(ObjectProvider<JavaMailSender> sender,
                                        @Value("${spring.mail.username:}") String usuario,
                                        @Value("${nord-tool.mail.from:}") String remetente) {
        this.sender = sender;
        this.usuario = usuario == null ? "" : usuario.trim();
        this.remetente = remetente == null || remetente.isBlank() ? this.usuario : remetente.trim();
    }

    @Override
    public boolean configurado() {
        return !usuario.isEmpty() && sender.getIfAvailable() != null;
    }

    @Override
    public ResultadoEnvio enviar(String para, String assunto, String texto, String html) {
        if (!configurado()) return new ResultadoEnvio(Situacao.NAO_CONFIGURADO, null);
        try {
            JavaMailSender smtp = sender.getObject();
            if (html == null) {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom("NordTool <" + remetente + ">");
                msg.setTo(para);
                msg.setSubject(assunto);
                msg.setText(texto);
                smtp.send(msg);
            } else {
                MimeMessage mime = smtp.createMimeMessage();
                MimeMessageHelper m = new MimeMessageHelper(mime, true, "UTF-8");
                m.setFrom("NordTool <" + remetente + ">");
                m.setTo(para);
                m.setSubject(assunto);
                m.setText(texto, html);
                m.addInline("logo", LOGO, "image/png");
                smtp.send(mime);
            }
            return ResultadoEnvio.ENVIADO;
        } catch (AddressException ex) {
            return new ResultadoEnvio(Situacao.FALHA_DEFINITIVA, ex.getClass().getSimpleName());
        } catch (MessagingException ex) {
            return new ResultadoEnvio(Situacao.FALHA_TEMPORARIA, ex.getClass().getSimpleName());
        } catch (MailParseException ex) {
            return new ResultadoEnvio(Situacao.FALHA_DEFINITIVA, ex.getClass().getSimpleName());
        } catch (MailSendException ex) {
            return new ResultadoEnvio(enderecoRecusado(ex) ? Situacao.FALHA_DEFINITIVA : Situacao.FALHA_TEMPORARIA,
                    ex.getClass().getSimpleName());
        } catch (RuntimeException ex) {
            return new ResultadoEnvio(Situacao.FALHA_TEMPORARIA, ex.getClass().getSimpleName());
        }
    }

    /** O servidor recusou o destinatário (5xx no RCPT TO): tentar de novo não muda nada. */
    static boolean enderecoRecusado(MailSendException ex) {
        for (Exception causa : ex.getFailedMessages().values()) {
            if (causa instanceof SendFailedException s && s.getInvalidAddresses() != null && s.getInvalidAddresses().length > 0) {
                return true;
            }
        }
        return false;
    }
}
