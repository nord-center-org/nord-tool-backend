package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.exception.ConflitoException;
import org.postgresql.util.PSQLException;
import org.springframework.dao.DataAccessException;
import java.util.function.Supplier;

/** Maps only the account-exclusive match invariant to a normal API conflict. */
public final class WilddrawPartidaAtiva {
    private WilddrawPartidaAtiva(){}
    public static <T> T reservar(Supplier<T> sql) {
        try { return sql.get(); }
        catch(DataAccessException erro) {
            for(Throwable causa=erro;causa!=null;causa=causa.getCause()) {
                if(causa instanceof PSQLException) {
                    var pg=(PSQLException)causa;
                    var detalhe=pg.getServerErrorMessage();
                    if("23505".equals(pg.getSQLState())&&detalhe!=null
                            &&"uk_wilddraw_partida_exclusiva".equals(detalhe.getConstraint()))
                        throw new ConflitoException("WILDDRAW_PARTIDA_ATIVA",
                                "Existe uma partida oficial ativa nesta conta. Retome ou encerre essa partida.");
                }
            }
            throw erro;
        }
    }
}
