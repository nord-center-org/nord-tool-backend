package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.ProvedorEmailService.Situacao;
import jakarta.mail.Address;
import jakarta.mail.SendFailedException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProvedorEmailSmtpServiceImplTest {

    private JavaMailSender mailSender;
    private ObjectProvider<JavaMailSender> sender;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        mailSender = mock(JavaMailSender.class);
        sender = mock(ObjectProvider.class);
        when(sender.getIfAvailable()).thenReturn(mailSender);
        when(sender.getObject()).thenReturn(mailSender);
    }

    @Test
    void naoEstaConfiguradoSemUsuarioOuSemSmtp() {
        assertFalse(new ProvedorEmailSmtpServiceImpl(sender, null, null).configurado());
        assertFalse(new ProvedorEmailSmtpServiceImpl(sender, "  ", "x@nord.com").configurado());

        when(sender.getIfAvailable()).thenReturn(null);
        assertFalse(new ProvedorEmailSmtpServiceImpl(sender, "smtp@nord.com", null).configurado());
    }

    @Test
    void semConfiguracaoNaoEnviaENaoFalha() {
        ProvedorEmailSmtpServiceImpl service = new ProvedorEmailSmtpServiceImpl(sender, "", "");

        assertEquals(Situacao.NAO_CONFIGURADO, service.enviar("a@b.com", "Assunto", "Texto", null).situacao());
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void enviaUsandoOUsuarioComoRemetentePadrao() {
        ProvedorEmailSmtpServiceImpl service = new ProvedorEmailSmtpServiceImpl(sender, " smtp@nord.com ", " ");

        assertTrue(service.configurado());
        assertTrue(service.enviar("a@b.com", "Assunto", "Texto", null).enviado());

        ArgumentCaptor<SimpleMailMessage> msg = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(msg.capture());
        assertEquals("NordTool <smtp@nord.com>", msg.getValue().getFrom());
        assertArrayEquals(new String[]{"a@b.com"}, msg.getValue().getTo());
        assertEquals("Assunto", msg.getValue().getSubject());
        assertEquals("Texto", msg.getValue().getText());
    }

    @Test
    void enviaComRemetenteConfigurado() {
        ProvedorEmailSmtpServiceImpl service = new ProvedorEmailSmtpServiceImpl(sender, "smtp@nord.com", " nao-responda@nord.com ");

        assertTrue(service.enviar("a@b.com", "Assunto", "Texto", null).enviado());

        ArgumentCaptor<SimpleMailMessage> msg = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(msg.capture());
        assertEquals("NordTool <nao-responda@nord.com>", msg.getValue().getFrom());
    }

    @Test
    void falhaDeEnvioDevolveFalseSemPropagar() {
        doThrow(new MailSendException("smtp fora")).when(mailSender).send(any(SimpleMailMessage.class));
        ProvedorEmailSmtpServiceImpl service = new ProvedorEmailSmtpServiceImpl(sender, "smtp@nord.com", null);

        assertEquals(Situacao.FALHA_TEMPORARIA, service.enviar("a@b.com", "Assunto", "Texto", null).situacao());
        assertEquals("MailSendException", service.enviar("a@b.com", "Assunto", "Texto", null).erro());
    }

    @Test
    void enderecoMalFormadoEFalhaDefinitiva() {
        doThrow(new MailParseException("endereço")).when(mailSender).send(any(SimpleMailMessage.class));
        ProvedorEmailSmtpServiceImpl service = new ProvedorEmailSmtpServiceImpl(sender, "smtp@nord.com", null);

        assertEquals(Situacao.FALHA_DEFINITIVA, service.enviar("x", "Assunto", "Texto", null).situacao());
    }

    @Test
    void destinatarioRecusadoPeloServidorEFalhaDefinitiva() throws Exception {
        SendFailedException recusa = new SendFailedException("550", null, new Address[0],
                new Address[0], new Address[]{new InternetAddress("a@b.com")});
        doThrow(new MailSendException(Map.of(new Object(), recusa))).when(mailSender).send(any(SimpleMailMessage.class));
        ProvedorEmailSmtpServiceImpl service = new ProvedorEmailSmtpServiceImpl(sender, "smtp@nord.com", null);

        assertEquals(Situacao.FALHA_DEFINITIVA, service.enviar("a@b.com", "Assunto", "Texto", null).situacao());
    }

    @Test
    void outraFalhaQualquerETemporaria() {
        doThrow(new IllegalStateException("x")).when(mailSender).send(any(SimpleMailMessage.class));
        ProvedorEmailSmtpServiceImpl service = new ProvedorEmailSmtpServiceImpl(sender, "smtp@nord.com", null);

        assertEquals(Situacao.FALHA_TEMPORARIA, service.enviar("a@b.com", "Assunto", "Texto", null).situacao());
        assertFalse(service.enviar("a@b.com", "Assunto", "Texto", null).enviado());
    }

    @Test
    void comHtmlMandaAsDuasVersoesEOLogoEmbutido() throws Exception {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        ProvedorEmailSmtpServiceImpl service = new ProvedorEmailSmtpServiceImpl(sender, "smtp@nord.com", null);

        assertTrue(service.enviar("a@b.com", "Assunto", "Texto", "<p>Oi <img src=\"cid:logo\"></p>").enviado());

        ArgumentCaptor<MimeMessage> msg = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(msg.capture());
        msg.getValue().saveChanges();
        assertEquals("Assunto", msg.getValue().getSubject());
        java.io.ByteArrayOutputStream bruto = new java.io.ByteArrayOutputStream();
        msg.getValue().writeTo(bruto);
        String corpo = bruto.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(corpo.contains("text/plain") && corpo.contains("text/html"));
        assertTrue(corpo.contains("Content-ID: <logo>") && corpo.contains("image/png"));
        assertTrue(msg.getValue().getContent() instanceof MimeMultipart);
    }

    @Test
    void htmlComEnderecoInvalidoEFalhaDefinitivaEOutroErroETemporario() {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        ProvedorEmailSmtpServiceImpl service = new ProvedorEmailSmtpServiceImpl(sender, "smtp@nord.com", null);
        assertEquals(Situacao.FALHA_DEFINITIVA, service.enviar("a b@@", "A", "T", "<p>h</p>").situacao());

        when(mailSender.createMimeMessage()).thenThrow(new IllegalStateException("x"));
        assertEquals(Situacao.FALHA_TEMPORARIA, service.enviar("a@b.com", "A", "T", "<p>h</p>").situacao());
    }
}
