# PiriPhone Android
App Android nativo, interface neon futurista e comunicação HTTPS direta com a operadora, sem WebView ou abertura de sites.

## Integração de telefonia
O adaptador nativo TelnyxProvider implementa a API v2 documentada no [repositório oficial Telnyx Java](https://github.com/team-telnyx/telnyx-java/blob/master/api.md). O app usa HTTPS nativo, não incorpora o SDK JVM.
- GET /available_phone_numbers: catálogo real por país.
- GET /phone_numbers: números já atribuídos à conta.
- POST /number_orders: solicitação individual somente após confirmação explícita do titular e nova verificação das tarifas inicial e mensal iguais a zero. Se qualquer valor for desconhecido, diferente de zero ou a oferta desaparecer, não envia pedido. Tarifas de tráfego, impostos ou outros custos podem existir.
- Não gera números públicos aleatórios. Não garante oferta gratuita, aprovação, SMS ou chamadas. O pedido pode exigir documentação.
- A chave da conta fica em memória, nunca no repositório. Use apenas em uma instalação pessoal confiável. Para distribuição pública, implementar autenticação e backend privado com credenciais protegidas.
- Ramais offline são identificadores de teste, não telefones públicos.

## Compilar
JDK 17, Android SDK 35, Gradle 8.7:
```
cd android
gradle assembleDebug
```
APK: app/build/outputs/apk/debug/app-debug.apk. O workflow Android APK publica o arquivo como artifact quando terminar com sucesso.
