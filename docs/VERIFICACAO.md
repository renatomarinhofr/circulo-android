# Verificação da versão 1.2.0

Pacote `br.com.circulo.app`, código de versão 3 (`1.2.0`).

- Compilação do APK de depuração (`:app:assembleDebug`) concluída.
- 24 testes unitários (`PhoneNumberMatcherTest` e `ScreeningPolicyTest`) aprovados.
- Android Lint (`:app:lintDebug` com `warningsAsErrors = true`): 0 erros, 0 avisos.
- Validação do contrato visual (`npx @google/design.md lint DESIGN.md`): 0 erros, 0 avisos de contraste WCAG AA.
- Manifesto sem permissão `INTERNET`; todas as artes geradas estão embutidas localmente em `app/src/main/res/drawable-nodpi/`.

## Emulador Android 16 (API 36)

Testado com chamadas reais simuladas pelo modem virtual (`adb emu gsm call`) com o contato salvo `+55 11 98765-4321`:

| Cenário | Resultado observado |
| --- | --- |
| Contato salvo (`+5511987654321`) | Permitido (`state=RINGING`) e registrado no diagnóstico como `Permitida · Contato_SP` |
| Contato salvo com código de operadora (`01511987654321`) | Permitido (`state=RINGING`) mesmo com SIM em região diferente de `BR` |
| Número fora da agenda com outro DDD (`+5521987654321`, mesmos 9 dígitos finais) | Rejeitado em ~51 ms pela Camada 1 e registrado em `Histórico` |
| Número fora da agenda com código de operadora e outro DDD (`01521987654321`) | Rejeitado imediatamente pela Camada 1 |
| Telemarketing (`03031234567`) | Rejeitado em ~51 ms pela Camada 1 |
| Chamada fora da agenda com `ROLE_CALL_SCREENING` removido (`+5511944445555`) | Rejeitado em ~155 ms pela Camada 2 (`Escudo reforçado · fora da agenda`) |

Também foram inspecionados visualmente no emulador: telas `Proteção`, `Histórico`, `Ajustes`, folhas `Blindagem do aparelho` e `Testar um número`, temas escuro e claro, fonte ampliada em `1,3×` e layout amplo em paisagem (`NavigationRail`).

## APK publicado

Arquivo: `circulo-1.2.0-teste.apk`.

SHA-256:

```text
9829fdf7bda8f7670b9bcafc61434fc52a3407a0926a2fc53b24210824d8540e
```

Certificado SHA-256 (assinatura de desenvolvimento):

```text
a689e1fc43c16bd3ca97aff3aee2ef812f235c7f469ce8d36b9e519f7bfca649
```

Nota de atualização: este certificado difere do usado na `v1.1.0` (`16c79cbf...`); quem já tem a `v1.1.0` instalada precisa desinstalá-la antes de instalar a `v1.2.0`.
