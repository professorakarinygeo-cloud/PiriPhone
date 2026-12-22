# PiriPhone Android

Aplicativo Android nativo (Java), sem WebView e sem depender da interface web do projeto.

- Consulta somente leitura ao catálogo de números reais da Telnyx e aos números já atribuídos à sua conta.
- A chave privada é inserida apenas no aplicativo, permanece em memória e não é enviada ao GitHub.
- Não faz compras, ativações, pedidos, chamadas ou recebimento de SMS. Um número exibido no catálogo ainda não é seu.
- O gerador offline cria ramais internos de teste, não números públicos.
- Atribuir números públicos e receber chamadas ou SMS requer serviço de telefonia e configuração apropriada. Disponibilidade e tarifas variam.

## Compilar

JDK 17, Android SDK 35 e Gradle 8.7:
```
cd android
gradle assembleDebug
```
O APK está em app/build/outputs/apk/debug/app-debug.apk. O workflow Android APK também pode disponibilizar esse arquivo nos artifacts do GitHub Actions.
