# Arquitetura e Blindagem do Círculo (v1.2.0)

O Círculo usa uma defesa em duas camadas para impedir que números fora da agenda ou números ocultos furem o bloqueio em aparelhos Android reais (`minSdk = 29`, `targetSdk = 36`, **sem permissão `INTERNET`**).

## Camada 1: `CirculoScreeningService` (`CallScreeningService`)

- Atua quando o Círculo detém `RoleManager.ROLE_CALL_SCREENING` e responde ao Telecom antes de o telefone tocar (média observada em emulador Android 16: ~50 ms, bem abaixo do limite de 5.000 ms).
- Avalia `DIRECTION_INCOMING` e também `DIRECTION_UNKNOWN` (mitigando falhas de fabricantes em VoLTE, Wi-Fi Calling e Dual-SIM), ignorando apenas `DIRECTION_OUTGOING` (respondendo explicitamente `ALLOW`).
- Aceita esquemas `tel`, `sip` e `sips` (case-insensitive), consulta fallback em `gatewayInfo.originalAddress` e bloqueia identificadores nulos/restritos quando `blockHiddenNumbers` está ativo.
- Nunca bloqueia chamadas de emergência (`PROPERTY_EMERGENCY_CALLBACK_MODE`, `PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL` e `TelephonyManager.isEmergencyNumber`).
- Declarado com `android:directBootAware="true"`, lendo `ProtectionPreferences` em **Device-Protected Storage** (`createDeviceProtectedStorageContext()`) com migração automática das preferências de versões anteriores.

## Verificação estrita da agenda (`PhoneNumberMatcher` + `ContactRepository`)

Sem `READ_CONTACTS`, o Android decide sozinho se um número está na agenda usando `PhoneLookup`, que aplica correspondência da direita para a esquerda (`MIN_MATCH = 7`) e inclui diretórios sincronizados — permitindo que chamadas de outros DDDs com final semelhante furem o filtro sem jamais acionar o serviço.

Quando `READ_CONTACTS` é concedida (100% local, apenas índice em memória atualizado via `ContentObserver`):

- Normaliza `+55`, `55`, prefixos de seleção de operadora (`015`, `021`, `031`, `041`), `0` de tronco, URIs `sip:...@...`, números especiais (`0303`, `0800`, `4004`) e números internacionais.
- Exige **igualdade estrita de DDD** sempre que ambos os lados possuem DDD.
- Aceita equivalência do 9º dígito móvel brasileiro **somente dentro do mesmo DDD** (nunca para fixos ou DDDs diferentes).
- Nunca faz correspondência por cauda de 7 dígitos.

Se o usuário optar por não conceder `READ_CONTACTS`, o app continua operando pelo pré-filtro padrão do Android e sinaliza isso no painel de Blindagem.

## Camada 2: `FallbackCallReceiver` (Escudo Reforçado)

O AOSP suprime chamadas com apresentação `PRESENTATION_RESTRICTED` / `PRESENTATION_UNKNOWN` / `PRESENTATION_UNAVAILABLE` do `CallScreeningService`, e alguns fabricantes/Dual-SIM deixam chamadas escaparem da Camada 1.

Quando o usuário ativa o Escudo Reforçado (`READ_CONTACTS`, `READ_PHONE_STATE`, `READ_CALL_LOG`, `ANSWER_PHONE_CALLS`):

- Escuta `ACTION_PHONE_STATE_CHANGED` em `EXTRA_STATE_RINGING`, ignorando estritamente o primeiro broadcast sem `EXTRA_INCOMING_NUMBER`.
- Rejeita via `TelecomManager.endCall()` números ocultos (quando `blockHiddenNumbers` está ativo) e números confirmadamente fora da agenda via `ContactRepository`.
- **Invariante de segurança:** jamais desliga uma chamada com número identificável se `READ_CONTACTS` não estiver concedida ou se o aparelho ainda estiver bloqueado em Direct Boot.
- Deduplica registros em `BlockedCallStore` dentro de uma janela de 5 segundos para evitar entradas duplicadas no histórico.

## Persistência local e diagnóstico

- `BlockedCallStore` (SQLite v2, migração não-destrutiva a partir da v1) armazena até 200 bloqueios dos últimos 30 dias com o motivo exato (`OUTSIDE_CONTACTS`, `HIDDEN_NUMBER`, `FALLBACK_OUTSIDE_CONTACTS`, `FALLBACK_HIDDEN_NUMBER`) e os últimos 30 eventos locais de triagem (`screening_events`) para diagnóstico.
- Backup automático e transferência de dados permanecem desativados no manifesto.

## Identidade visual e acessibilidade

O contrato de design está versionado e validado em [DESIGN.md](../DESIGN.md) (`Circulo Obsidian Sanctuary`), utilizando artes locais em WebP (`app/src/main/res/drawable-nodpi/`) sem hotlinks externos, suporte a temas Claro/Escuro/Sistema, escala de fonte ampliada (`1.3×`), `NavigationRail` em telas `>= 600 dp`, alvos de toque mínimos de `48 dp` e respeito integral a `ValueAnimator.areAnimatorsEnabled()`.
