# Wilddraw: consultas sem escrita e apuração explícita

Os endpoints públicos, parâmetros, respostas e checagens de autorização continuam os mesmos; os GETs agora ficam em controllers de leitura. A consulta de ranking, de relíquias e de edição não dispara fechamento de premiação.

A apuração automática é um comando interno. O job legado mantém a configuração existente e o novo job V2 só funciona com wilddraw.competicao-v2.habilitada=true e wilddraw.eventos.premiacao-habilitada=true; o intervalo padrão permanece 300000 ms. Os dois fechamentos são transacionais, revalidam o término do evento e adquirem os bloqueios existentes; repetir a apuração não concede prêmios novamente. Não habilitar as flags em Develop/produção sem as migrações e a validação do responsável.

Testes PostgreSQL isolados usam exclusivamente o cluster wd-save-q106-db-20261228/cluster em localhost:55476; os bancos CQRS são cópias novas, separadas das provas anteriores: wilddraw_competicao_cqrs_qa e wilddraw_reliquia_cqrs_qa. Os testes conferem nome e diretório do banco antes de qualquer operação.
