package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.write.WilddrawComercioOficialController;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Guarda de contrato HTTP, autorização e limites da fronteira do servidor. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawComercioOficialControllerGuardTest {
    private final WilddrawComercioOficialServico servico=mock(WilddrawComercioOficialServico.class);
    private final WilddrawComercioOficialController c=new WilddrawComercioOficialController(servico,new ObjectMapper());
    private static MockHttpServletRequest req(String corpo){var r=new MockHttpServletRequest();r.setContent(corpo.getBytes(StandardCharsets.UTF_8));r.setContentType("application/json");return r;}
    @Test void publicaSomenteContratoFechadoSemContaCliente()throws Exception{
        UUID op=UUID.randomUUID(),id=UUID.randomUUID();
        var oferta=new WilddrawComercioOficialServico.Oferta(id,"compra:"+op,"arco-freixo","MERCADO",50,null,"ABERTA","2026-12-29T12:00:00Z",true,2,0);
        when(servico.publicar(op,"compra:"+op,"MERCADO",50,null)).thenReturn(oferta);
        String base="{\"idOperacao\":\""+op+"\",\"item\":\"compra:"+op+"\",\"modalidade\":\"MERCADO\",\"preco\":50,\"desejada\":null}";
        assertEquals(oferta,c.publicar(req(base)).getBody().getBody());
        verify(servico).publicar(op,"compra:"+op,"MERCADO",50,null);
        assertThrows(EntradaInvalidaException.class,()->c.publicar(req(base.replace("\"preco\":50","\"preco\":50,\"conta\":8"))));
        assertThrows(EntradaInvalidaException.class,()->c.publicar(req(base.replace("\"preco\":50","\"preco\":50,\"preco\":1"))));
        assertThrows(EntradaInvalidaException.class,()->c.publicar(req(base.replace("\"preco\":50","\"preco\":50.5"))));
        assertThrows(EntradaInvalidaException.class,()->c.publicar(req(base+"{}")));
        assertThrows(EntradaInvalidaException.class,()->c.publicar(req("\""+ "x".repeat(4096)+"\"")));
        verifyNoMoreInteractions(servico);
    }
    @Test void aceitarNaoConfiaEmIdentidadeDeVendedorPrecoOuCarteira()throws Exception{
        UUID oferta=UUID.randomUUID(),op=UUID.randomUUID();
        var r=new WilddrawComercioOficialServico.Recibo(oferta,op,"COMPRADOR",null,null,"troca:"+oferta+":a","arco-freixo",50,0,2L,450L,"2026-12-29T12:00:00Z",false);
        when(servico.aceitar(op,oferta,1,null)).thenReturn(r);
        String base="{\"idOperacao\":\""+op+"\",\"revisaoBase\":1,\"itemPermuta\":null}";
        assertEquals(r,c.aceitar(oferta.toString(),req(base)).getBody().getBody());
        verify(servico).aceitar(op,oferta,1,null);
        assertThrows(EntradaInvalidaException.class,()->c.aceitar(oferta.toString(),req(base.replace("\"revisaoBase\":1","\"revisaoBase\":1,\"preco\":0"))));
        assertThrows(EntradaInvalidaException.class,()->c.aceitar(oferta.toString(),req(base.replace("\"revisaoBase\":1","\"revisaoBase\":-1"))));
        assertThrows(EntradaInvalidaException.class,()->c.aceitar("nao-uuid",req(base)));
        assertThrows(EntradaInvalidaException.class,()->c.aceitar(oferta.toString(),req(base.replace("\"itemPermuta\":null","\"itemPermuta\":{\"conta\":7}"))));
        verifyNoMoreInteractions(servico);
    }
}
