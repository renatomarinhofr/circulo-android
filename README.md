# Círculo

Bloqueie chamadas de números fora da sua agenda e números ocultos. Um app gratuito para Android, feito com Kotlin e Jetpack Compose, sem cadastro e **sem permissão de internet**.

**[Baixar APK v1.2.0](https://github.com/renatomarinhofr/circulo-android/releases/download/v1.2.0/circulo-1.2.0-teste.apk)** · [Todas as versões](https://github.com/renatomarinhofr/circulo-android/releases)

Requer **Android 10 ou superior** e um celular com suporte à identificação e ao bloqueio de chamadas. O APK disponível é uma versão de teste com assinatura de desenvolvimento.

## Telas

| Proteção | Histórico | Ajustes |
| :---: | :---: | :---: |
| <img src="docs/screenshots/protecao.png" alt="Proteção ativa no Círculo com blindagem 4/4" width="230"> | <img src="docs/screenshots/historico.png" alt="Histórico de chamadas bloqueadas no Círculo" width="230"> | <img src="docs/screenshots/ajustes.png" alt="Ajustes e blindagem do Círculo" width="230"> |

Prints do emulador Android 16 (API 36). Os números exibidos no histórico são fictícios de teste.

## Como funciona (Blindagem em 4 camadas)

- **1. Filtro nativo do Android (`CallScreeningService`):** rejeita chamadas desconhecidas antes de o telefone tocar, inclusive após reiniciar o aparelho (Direct Boot).
- **2. Verificação estrita da agenda (`READ_CONTACTS` local):** compara DDD, código de operadora (`015`, `021`, `041`), `+55` e 9º dígito localmente na memória, fechando a brecha de correspondência pelos últimos 7 dígitos do Android que deixava números de outros DDDs furarem o bloqueio.
- **3. Bateria sem restrições:** impede que Samsung (One UI), Xiaomi (HyperOS/MIUI) e Motorola adormeçam o bloqueador em segundo plano.
- **4. Escudo reforçado (2ª camada):** captura chamadas de números ocultos/restritos e eventuais falhas de Dual-SIM ou VoLTE que o sistema não encaminha ao filtro padrão.
- **Pausa temporária:** esperando uma entrega ou serviço? Pause por 15 minutos, 1 hora ou 8 horas — a proteção volta automaticamente.
- **Simulador integrado:** toque na lupa no topo para testar qualquer número na hora e conferir se ele seria bloqueado ou permitido.

O Círculo não declara permissão `INTERNET`: contatos, histórico e diagnóstico local nunca saem do aparelho. Chamadas de WhatsApp e outros apps VoIP de terceiros ficam fora do filtro telefônico do Android.

## Instalar e ativar

1. [Baixe o APK v1.2.0](https://github.com/renatomarinhofr/circulo-android/releases/download/v1.2.0/circulo-1.2.0-teste.apk) e abra o arquivo no celular. Se o Android solicitar, permita a instalação pelo navegador ou gerenciador de arquivos usado.
   - **Se já tiver a v1.1.0 instalada:** desinstale a v1.1.0 antes de instalar a v1.2.0, pois esta compilação usa um certificado de desenvolvimento diferente.
2. Abra o **Círculo**, toque em **Ativar meu círculo** e escolha o Círculo como app de identificação e bloqueio de chamadas.
3. Toque em **Blindar agora** para completar as 4 camadas (especialmente **Agenda estrita**, **Bateria sem restrições** e **Escudo reforçado**).
4. Em aparelhos Samsung ou Google Telefone, desative filtros de spam nativos concorrentes caso interfiram no papel do Círculo.

## Compilar e testar

Use JDK 17+, Android SDK 36 e execute:

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

O APK fica em `app/build/outputs/apk/debug/app-debug.apk`. Veja o contrato visual em [DESIGN.md](DESIGN.md), [como o filtro funciona](docs/ARQUITETURA.md) e [o que foi verificado](docs/VERIFICACAO.md).

## Licença

[MIT](LICENSE). A fonte Manrope mantém sua [licença SIL Open Font License](licenses/Manrope-OFL.txt).
