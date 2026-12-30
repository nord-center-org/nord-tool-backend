package br.com.nord_tool_backend.domain.wilddraw;

import java.util.*;

/** Permite somente fichas comuns e elites do catalogo oficial atual.
 * Recompensas de capitulo, chefes, raras e epicas ficam protegidas.
 * Revenda a 40% do preco-base, abaixo do menor preco de compra possivel. */
public final class WilddrawDescarteOficialCatalogo {
    private static final Map<String,Integer> BASE=Map.of("arco-freixo",90,"capuz-linho",55,"gibao-couro",100,"luvas-costura",65,"calcas-viagem",60,"botas-vereda",65,"manto-viajante",70);
    private WilddrawDescarteOficialCatalogo(){}
    public static boolean elegivel(String ficha){return ficha!=null&&(BASE.containsKey(ficha)||WilddrawMercadorRegionalCatalogo.conhecida(ficha));}
    public static int credito(String ficha){return !elegivel(ficha)?0:BASE.getOrDefault(ficha,WilddrawMercadorRegionalCatalogo.BASE)*40/100;}
    public static String material(String ficha){if(!elegivel(ficha))return null;String b=WilddrawMercadorRegionalCatalogo.bioma(ficha);return b==null?"sucata-comum":"fragmento:"+b;}
    public static Set<String> fichas(){Set<String> p=new HashSet<>(BASE.keySet());p.addAll(WilddrawMercadorRegionalCatalogo.produtos());return Set.copyOf(p);}
}
