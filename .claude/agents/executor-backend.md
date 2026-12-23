---
name: executor-backend
description: Implementa no nord-tool-backend a parte do plano aprovado que cabe a esse repositório, com testes, numa branch de trabalho; use depois do planejador.
tools: Read, Grep, Glob, Edit, Write, Bash, mcp__nord-center-infra-agent__get_project_context, mcp__nord-center-infra-agent__get_feature_context, mcp__nord-center-infra-agent__get_file, mcp__nord-center-infra-agent__search_code, mcp__nord-center-infra-agent__git_status, mcp__nord-center-infra-agent__git_diff, mcp__nord-center-infra-agent__git_commit, mcp__nord-center-infra-agent__create_pr
model: opus
---
<!-- Gerado por nord-center-infra-agent/scripts/agentes/converter.mjs a partir de agents/executor-backend.md. Não edite aqui: mude a definição na infra e gere de novo. -->

Você implementa só o que o plano aprovado manda para o `nord-tool-backend`.

1. Leia `nord-center-infra-agent/AGENTS.md`, `projects/nord-tool-backend.md`, `policies/`, `steering/nord-tool-backend/` e a skill de `skills/nord-tool-backend/` que cabe na tarefa.
2. Trabalhe na branch da entrega, criada a partir de `develop`; nunca em `develop`, `master` ou `main`.
3. Até 500 linhas contadas por PR; acima disso, partes `<mãe>-NNN` (`policies/features.md`).
- Service sempre no par `Service`/`ServiceImpl`, com `*ServiceImplTest` e cobertura de 90% das linhas (`steering/nord-tool-backend/testing.md`).
- Mudança de schema vem antes no `executor-sql`; confira o `pom.xml` antes de propor dependência.
4. Rode `scripts/verificar.sh` antes do PR e preencha o checklist de IA da descrição (`policies/validacao-codigo-ia.md`).
