package br.com.nord_tool_backend.service.impl;

import java.time.LocalDate;
import java.util.*;

/** As 20 fichas de elite da loja Wilddraw, na ordem original congelada.
 * Nenhuma ficha exclusiva de chefe. Rotacao e descontos iguais ao catalogo
 * local; reputacao nesta fatia vem unicamente de capitulos oficiais concluidos. */
final class WilddrawMercadorRegionalCatalogo {
    static final String VERSAO="loja-regional-v1";
    static final int BASE=185;
    static final int ESTOQUE=1;
    private static final List<String> PRODUTOS=List.of(
        "manto-espinheiro","luvas-cristal","capuz-penumbra","manto-barqueiro","gibao-lastro","luvas-escoria",
        "manto-penas-gesso","botas-pressao","manto-grifo-espigao","braceadeiras-torre-caida","manto-condor-cobre","capuz-indice-selado","luvas-teia-micelio",
        "botas-garca-galho","perneiras-pantera-chuva","luvas-corcel-mares","capuz-cisne-camarote","perneiras-aqueduto","manto-dorso-estrato","manto-fenix-basalto");
    private WilddrawMercadorRegionalCatalogo(){}
    static List<String> produtos(){return PRODUTOS;}
    static boolean conhecida(String produto){return produto!=null&&PRODUTOS.contains(produto);}
    static String bioma(String produto){int i=PRODUTOS.indexOf(produto);return i<0?null:WilddrawEconomiaProgressaoDados.BIOMAS.get(i);}
    static boolean ativa(String produto,LocalDate dia){
        int i=PRODUTOS.indexOf(produto);if(i<0||dia==null)return false;long d=dia.toEpochDay();
        if(i<6)return Math.floorMod(i-Math.floorMod(d,6),6)<3;
        int fase=0;for(char c:(bioma(produto)+":"+produto).toCharArray())fase=(fase*31+c)%6;
        return Math.floorMod(d+fase,6)<3;
    }
    static int tier(int concluidos){return Math.max(0,Math.min(3,concluidos));}
    static int preco(int concluidos){return (BASE*(100-tier(concluidos)*5)+99)/100;}
    static Map<String,Integer> reputacao(List<WilddrawEconomiaProgressaoDados.Capitulo> capitulos){
        Map<String,Integer> v=new HashMap<>();for(var c:capitulos)if(c.isConcluido())v.merge(c.getBioma(),1,(a,b)->Math.min(3,a+b));
        return Map.copyOf(v);
    }
}
