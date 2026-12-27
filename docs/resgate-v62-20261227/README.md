# Resgate Wilddraw — nord-tool-backend

Checkpoint de recuperação; **não mesclar esta branch**. 3 commits, 11 arquivos novos: evento, replay, calendário, premiação e testes. Bundle validado por `git bundle verify` e filtrado por indicadores de segredos no diff. Tamanho 43534 bytes; SHA-256 `9028fe4aa4086868ac597f2ec1eb4d488dd8194237e627184ca254397aaf4691`. Ref exata `feature-games-v62` em `c76bb5c6c8b04b32111c253af2384ca6c177ac42`, exige ancestral `9bf53c4d06b4bb3c13a06648cd84d66dcd784433`.

Recupere o bundle e use `git bundle verify` / `git bundle list-heads`, depois importe a ref para uma branch nova sem sobrescrever trabalho. Integração futura por partes revisadas, SQL → backend → frontend → infra. Nenhuma execução de migração, deploy ou merge efetuada.
