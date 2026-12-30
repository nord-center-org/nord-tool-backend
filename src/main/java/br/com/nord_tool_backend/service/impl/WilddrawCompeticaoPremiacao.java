package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.WilddrawEventoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;

/** Internal finalization only. No public operation can request a prize or submit a score. */
@RequiredArgsConstructor
class WilddrawCompeticaoPremiacao {
    private static final String[] NOMES={"Coroa do Guardiao","Arco do Juramento","Amuleto do Bastiao",
            "Broche da Vigilia","Insignia da Trilha"};
    private static final String[] FOGUEIRAS={"Coroa da Fogueira","Arco das Brasas","Amuleto do Arraial","Broche da Cinza","Insignia do Fogo"};
    private static final String[] MASCARAS={"Coroa do Eclipse","Arco das Mascaras","Amuleto dos Ecos","Broche da Abobora","Insignia do Veu"};
    private static final String[] LANTERNAS={"Coroa da Aurora","Arco das Lanternas","Amuleto da Geada","Broche do Farol","Insignia da Luz"};
    private static String[] nomes(WilddrawCompeticaoRegra r){
        if(!WilddrawCompeticaoV2ServiceImpl.MOTOR_FESTIVAL.equals(r.getVersaoMotor()))return NOMES;
        if(r.getEdicao().startsWith("festival-junino-"))return FOGUEIRAS;
        if(r.getEdicao().startsWith("festival-aboboras-"))return MASCARAS;
        if(r.getEdicao().startsWith("festival-lanternas-"))return LANTERNAS;
        return NOMES;
    }
    private static String medalhao(WilddrawCompeticaoRegra r){
        var nomes=nomes(r);
        return nomes==FOGUEIRAS?"Medalhao das Fogueiras":nomes==MASCARAS?"Medalhao das Mascaras":nomes==LANTERNAS?"Medalhao das Lanternas":"Medalhao da Jornada";
    }
    private static final String[] RARIDADES={"lendaria","epica","rara","incomum","comum"};
    private final WilddrawCompeticaoDados dados;
    private final WilddrawEventoRepository edicoes;
    private final TransactionTemplate tx;
    private final Clock relogio;

    void fechar(String particao){
        var inicial=dados.regra(particao);
        if(inicial.isEmpty())return;
        var r=inicial.get();
        tx.executeWithoutResult(status->{
            if(edicoes.bloquearEdicao(r.getRegra().getEdicao()).isEmpty())return;
            var atual=dados.bloquearRegra(r.getId());
            if(atual.isEmpty()||atual.get().isPremiada()||relogio.instant().isBefore(r.getRegra().getFimEdicao()))return;
            var ganhadores=dados.ranking(r.getId(),r.getRegra().topRanking());
            for(int i=0;i<ganhadores.size();i++){
                dados.premiarRanking(r,ganhadores.get(i).getUsuario(),i+1,
                        "wilddraw-v2-"+r.getId()+"-"+(i+1),nomes(r.getRegra())[i],RARIDADES[i]);
            }
            dados.premiarParticipacao(r,"wilddraw-v2-"+r.getId()+"-participacao",medalhao(r.getRegra()),"incomum");
            if(!dados.registrarPremiacao(r.getId(),relogio.instant()))
                throw new IllegalStateException("Fechamento da particao nao persistido");
        });
    }
}
