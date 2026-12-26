# Calendário Sexual

Aplicativo Android em Kotlin e Jetpack Compose para registrar encontros por dia. O [protótipo HTML](index.html) acompanha o projeto como referência visual e funcional.

## Uso

- Toque em um dia para registrar, editar, mover ou excluir. Ao mover para um dia ocupado, os valores são somados até o limite de 99. A exclusão e o registro rápido podem ser desfeitos por 12 segundos.
- O botão de registro rápido pede confirmação ao repetir um registro no mesmo dia.
- A aba Estatísticas mostra médias por semana, mês e ano, a evolução dos últimos seis períodos e a distribuição por dia da semana. A semana começa no domingo. As médias incluem períodos parciais e vazios. A comparação considera os dois últimos períodos completos.
- Em **Menu → Temas**, escolha a paleta, o modo claro ou escuro e a linguagem. O modo discreto usa “Calendário”, “registros” e nomes de arquivo neutros.

## Histórico e migração

O histórico fica no armazenamento privado do aplicativo. O app funciona offline e bloqueia capturas de tela. A senha é opcional. Quando configurada, protege o histórico e os novos backups. O app se bloqueia ao ir para o segundo plano, com exceção da seleção de arquivos. Também é possível bloquear pelo cadeado no cabeçalho.

Para migrar do navegador, use **Fazer backup** no HTML e selecione o JSON em **Menu → Importar backup** no Android. Confira a prévia antes de substituir o histórico. O app oferece a opção de salvar uma cópia do histórico atual. A senha local tem prioridade. Se o dispositivo estiver sem senha, você pode manter a senha do arquivo.

O formato v1 usa datas ISO e quantidades inteiras de 1 a 99. Arquivos com datas futuras são recusados. Se o relógio do dispositivo voltar, os registros locais posteriores a hoje ficam preservados e voltam a entrar nos cálculos quando a data chegar. As preferências são locais a cada instalação.

Os backups protegidos usam PBKDF2-HMAC-SHA256 com 600 mil iterações e AES-256-GCM, conforme o protótipo. Guarde a senha de cada arquivo. Sem senha, o JSON é legível por quem tiver acesso a ele.

## Compilar

Use JDK 17 ou 21, Android SDK 36 e um dispositivo ou emulador com Android 9 (API 28) ou superior. Abra a raiz no Android Studio ou configure `ANDROID_HOME` e execute:

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
```

O APK de depuração fica em `app/build/outputs/apk/debug/app-debug.apk`. Para instalar no dispositivo conectado, execute `./gradlew installDebug`.

## Arquitetura

O código fica em `app/src/main/java/br/com/otavio/calendario`.

- **domain** contém as regras de edição, a grade, os cálculos e o contrato de persistência em Kotlin puro.
- **data** implementa o contrato com gravação atômica, preferências locais e leitura e escrita do formato v1.
- **ui** contém as telas Compose e o ViewModel, que coordena o estado e as operações assíncronas através do contrato do domínio.
- **MainActivity** conecta as camadas e integra o ciclo de vida e o seletor de arquivos do Android.

A fonte DM Sans vem do protótipo e está disponível sob a [SIL Open Font License](DM-Sans-OFL.txt).
