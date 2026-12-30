# Wilddraw - competition v2 staging (not active)

The V2 API and neutral engine are implemented behind a default-off flag. They do not replace
an existing edition or accept browser scores. Keep the V1 endpoint operational until
the matching replay motor is bundled, reviewed, and tested with a disposable database.

## SQL and security boundary

- Draft SQL: DDL/141.wilddraw_competicao_v2_ddl.sql, after 140. It adds a rule table,
  nullable rule/expiration on previous attempts, partition-specific prizes and indexes.
  V1 rows stay null-rule; no old scores are imported or reclassified.
- Quota remains the existing unique edition/account/Brasilia-date key. Both V1 and V2
  lock the same edition row before reservation, so changing mode, difficulty, or version
  cannot issue a second attempt. A still-active V2 attempt also blocks another V1/V2
  reservation across midnight. V2 can recover its existing UUID until the earlier of
  the edition end or start+2h. A finished or expired same-day attempt consumes the quota.
- V1 lookup/finalization/ranking filters null-rule rows. **Deploy migration first,
  then updated backend, then V2 activation**; no V2 row may exist while an old V1
  binary that does not filter id_regra is running.
- V2 rule records have an authoritative partition (byte-for-byte JSON tuple from the
  frontend contract). A conflicting provision of the same partition but a changed
  bundle hash or prize threshold is rejected. Rule records must never be modified
  in-place by a deployment; new rule/motor versions create a new partition.
- V2 ranking is based on best verified score by authenticated account per partition;
  tie break is earliest achievement then stable account ID. Rewards are saved server-side
  under each partition; 3 monthly, 5 seasonal and a participation medal only after the
  preconfigured performance cut-off. Existing V1 reward IDs are untouched.
- The equipment neutral profile is a contract, not a separate loot grant. The
  simulator bundle must initialize fixed base attributes without account inventory,
  equipment, talents, boosts or relics. Prizes can be applied only in campaign.
- Training does not reserve a UUID, submit results, create prizes or write campaign
  progress. Offline training can use public rule data.

## Actual implementation staged

- WilddrawCompeticaoRegra: pure immutable rule / canonical partition / Brasilia date /
  reservation expiry / eligibility/participation policy.
- WilddrawCompeticaoDados: provision by server, active reservation read, same-table
  daily unique insert, account-scoped lookup, verified score persistence, partition
  ranking and award persistence.
- WilddrawCompeticaoTentativas: internal transactional reservation/reconnection and
  replay-only finalization, including time-bound validation and idempotent retries.
- WilddrawReplayV2: immutable SHA-256 bundle check, execute those verified bytes only,
  input consisting of server rule and replay controls, no account info/inventory;
  constrained Node memory/time/concurrency and allowlisted environment; verify response
  contains the exact partition, versioned contract and neutral profile.
- WilddrawCompeticaoPremiacao: internal transactional per-partition closure.
  The participation threshold and reward policy are chosen in advance by the server.

## Remaining before enabling

1. Freeze the real V2 engine after ongoing Wilddraw changes. Bundle it self-contained as
   `<versaoMotor>.cjs`; generate SHA-256 from the exact bundle, review the neutral kit and
   difficulty/mode handling, and test with actual client-recorded replays. The old V1
   script is **not** accepted as V2. A script response is the versioned contract,
   exact partition, neutral profile, concluded flag, and verified score; a nonterminal,
   malformed or mismatched response must reject the attempt.
2. Provision only supported rule/mode/difficulty combinations. A rule is selected by
   server-owned partition, not arbitrary fields from the request. Use same edition
   calendar/start/end. Fix participation cutoff per rule and review balance;
   never infer it from client rankings. No paid or new service is needed.
3. Build the authenticated API adapter using existing GAMES LEITURA/ESCRITA permissions.
   Return contract, id/account/regra/particao/diaBrasilia/inicio/expiraEm/situacao.
   POST reservation/retomada must enforce authenticated owner; finalization accepts
   only replay frames, capped request size. For training do not return a real attempt ID.
   Resume needs client-held replay checkpoint (same attempt ID, replay and seed), not a
   new game with a fresh UUID. Cross-device play requires explicitly synchronizing the
   replay checkpoint; do not pretend the UUID alone restores existing gameplay.
4. Expose status and per-partition read/ranking; award retrieval must use authenticated
   account and merge with legacy rewards without granting competitive bonuses.
   Schedule partition closure with the existing server mechanism only after QA.
5. Validate draft SQL in a separately approved disposable database using concurrency,
   old/new clients, midnight, expiry, duplicate completion, reward tie and race cases.
   Review rollback strategy, cross-version compatibility, and LGPD account deletion.
   Do not apply SQL to local NordTool: it may target production.
6. Exercise actual browser/mobile competition flow including disconnect/resume,
   rejection of wrong account/partitions, no scores for training, and a real replay
   for every approved mode/difficulty/version. Only then enable official V2 UI.

No migration, service launch, secret changes, publication, or database access was done.

## Local integration evidence, 2026-12-29

- Exact modern motor pinned as wilddraw-competicao-motor-v2.1 (SHA256 7459e03b443ba54220ec1224332b5d7d5881c74d18d4ee94f88b73263e654b72), only server-calendar selo/surto, three difficulty partitions and all 20 terrain families validated. Unsupported competitive rules fail closed. Six real terminal source/bundle replays matched byte-for-byte results; incomplete replay rejected.
- API authenticated by GAMES, default off; no-store; prefix private and CAS on operation UUID/revision, terminal completion against immutable exact replay. Unicode legitimate card IDs (titã) accepted by Java lexical checks, semantic card choices still enforced by pinned motor. V1 untouched except isolation by nullable rule ID.
- Actual PostgreSQL DDL140+141 synthetic DB: successful daily reservation/retake across Brasília midnight, account and partition isolation, immutable prefix, idempotent finalization, separate rank, verified participation and monthly top awards. Tests 4/4, earlier 12/12.
- Actual mobile browser/HTTP/JDBC/motor 390x844: neutral training did not reserve a ticket; 180-step checkpoint with lost response, reload same ticket and recovery of operation, terminal 532 steps and 80 points; first place only in easy partition, other partitions empty, daily button disabled, no page errors. Legacy endpoint absent only in isolated QA fixture; no real data or flag enabled.
- Still required: integrated gate in consolidated draft, account-wide match exclusion across campaign/editions, prize entitlement in canonical campaign, broader competitive modes and deployment review. No real environment changed.
