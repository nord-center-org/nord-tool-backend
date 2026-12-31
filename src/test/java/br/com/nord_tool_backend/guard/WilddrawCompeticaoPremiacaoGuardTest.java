package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.WilddrawEventoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import static org.mockito.Mockito.*;

/** Guarda da apuração autoritativa; particionamento e premiação não dependem do cliente. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawCompeticaoPremiacaoGuardTest {
    @Test void fechaMensalComTresESazonalComCincoMaisParticipacao(){
        for(String edicao:List.of("mensal-2026-12","festival-lanternas-2026")){
            int total=edicao.startsWith("mensal")?3:5;
            Instant fim=Instant.parse("2027-01-08T03:00:00Z");
            var regra=new WilddrawCompeticaoRegra(edicao,"selo","medio","v2","motor-test","jardim",
                    123,4,"ac".repeat(32),100,fim);
            var r=new WilddrawCompeticaoDados.RegraRegistrada(8,regra,false);
            var premiada=new WilddrawCompeticaoDados.RegraRegistrada(8,regra,true);
            var dados=mock(WilddrawCompeticaoDados.class);
            var edicoes=mock(WilddrawEventoRepository.class);
            var tx=mock(TransactionTemplate.class);
            doAnswer(i->{i.<Consumer<TransactionStatus>>getArgument(0).accept(mock(TransactionStatus.class));return null;})
                    .when(tx).executeWithoutResult(any());
            when(edicoes.bloquearEdicao(edicao)).thenReturn(Optional.of(new WilddrawEventoRepository.Fechamento(fim,total,false)));
            when(dados.regra(regra.particao())).thenReturn(Optional.of(r));
            when(dados.bloquearRegra(8)).thenReturn(Optional.of(r),Optional.of(premiada));
            var classificacao=java.util.stream.IntStream.range(0,total)
                    .mapToObj(i->new WilddrawCompeticaoDados.Classificado(i+1,"Jogador",500-i)).collect(java.util.stream.Collectors.toList());
            when(dados.ranking(8,total)).thenReturn(classificacao);
            when(dados.registrarPremiacao(8,fim)).thenReturn(true);
            var servico=new WilddrawCompeticaoPremiacao(dados,edicoes,tx,Clock.fixed(fim,ZoneOffset.UTC));
            servico.fechar(regra.particao());servico.fechar(regra.particao());
            verify(dados,times(total)).premiarRanking(eq(r),anyLong(),anyInt(),anyString(),anyString(),anyString());
            verify(dados,times(1)).premiarParticipacao(eq(r),anyString(),anyString(),anyString());
            verify(dados,times(1)).registrarPremiacao(8,fim);
        }
    }

    @Test void premioTematicoPreservaRaridadeEIdentidadePorEdicao(){
        for(String[] festa:List.of(new String[]{"junino","Coroa da Fogueira","Medalhao das Fogueiras"},new String[]{"aboboras","Coroa do Eclipse","Medalhao das Mascaras"},new String[]{"lanternas","Coroa da Aurora","Medalhao das Lanternas"})){
            String edicao="festival-"+festa[0]+"-2026";Instant fim=Instant.parse("2027-01-08T03:00:00Z");
            var regra=new WilddrawCompeticaoRegra(edicao,"surto","medio",WilddrawCompeticaoV2ServiceImpl.VERSAO_FESTIVAL,WilddrawCompeticaoV2ServiceImpl.MOTOR_FESTIVAL,"jardim",123,5,WilddrawCompeticaoV2ServiceImpl.SHA_FESTIVAL,400,fim);
            var r=new WilddrawCompeticaoDados.RegraRegistrada(8,regra,false);
            var dados=mock(WilddrawCompeticaoDados.class);var edicoes=mock(WilddrawEventoRepository.class);var tx=mock(TransactionTemplate.class);
            doAnswer(i->{i.<Consumer<TransactionStatus>>getArgument(0).accept(mock(TransactionStatus.class));return null;}).when(tx).executeWithoutResult(any());
            when(edicoes.bloquearEdicao(edicao)).thenReturn(Optional.of(new WilddrawEventoRepository.Fechamento(fim,5,false)));
            when(dados.regra(regra.particao())).thenReturn(Optional.of(r));
            when(dados.bloquearRegra(8)).thenReturn(Optional.of(r));
            when(dados.ranking(8,5)).thenReturn(List.of(new WilddrawCompeticaoDados.Classificado(7,"QA",500)));
            when(dados.registrarPremiacao(8,fim)).thenReturn(true);
            new WilddrawCompeticaoPremiacao(dados,edicoes,tx,Clock.fixed(fim,ZoneOffset.UTC)).fechar(regra.particao());
            verify(dados).premiarRanking(r,7L,1,"wilddraw-v2-8-1",festa[1],"lendaria");
            verify(dados).premiarParticipacao(r,"wilddraw-v2-8-participacao",festa[2],"incomum");
        }
    }
}
