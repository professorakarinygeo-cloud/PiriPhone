# PiriPhone Android
App Android nativo, interface neon futurista e comunicação HTTPS direta com a operadora, sem WebView ou abertura de sites.

## Integração de telefonia
O adaptador TelnyxProvider usa diretamente o [SDK oficial Telnyx Java](https://github.com/team-telnyx/telnyx-java), versão 6.102.0, publicado no Maven Central. O botão Gerar número real seleciona automaticamente uma oferta com tarifas inicial e mensal zeradas, se houver, e solicita confirmação antes do pedido.
- GET /available_phone_numbers: catálogo real por país.
- GET /phone_numbers: números já atribuídos à conta.
- POST /number_orders: solicitação individual somente após confirmação explícita do titular e nova verificação das tarifas inicial e mensal iguais a zero. Se qualquer valor for desconhecido, diferente de zero ou a oferta desaparecer, não envia pedido. Tarifas de tráfego, impostos ou outros custos podem existir.
- Não gera números públicos aleatórios. Não garante oferta gratuita, aprovação, SMS ou chamadas. O pedido pode exigir documentação.
- A chave da conta fica em memória, nunca no repositório. Use apenas em uma instalação pessoal confiável. Para distribuição pública, implementar autenticação e backend privado com credenciais protegidas.
- Ramais offline são identificadores de teste, não telefones públicos.

## Compilar
JDK 17, Android SDK 35, Gradle 8.11.1:
```
cd android
gradle assembleDebug
```
APK: app/build/outputs/apk/debug/app-debug.apk. O workflow Android APK publica o arquivo como artifact quando terminar com sucesso.

## Voz real (1.2)
A tela **Ligações reais** usa o SDK Android WebRTC oficial Telnyx 3.8.4, não simuladores nem o discador do chip. É um protótipo individual; funciona com a tela aberta. Não possui push FCM, notificações de chamada com o app fechado, chamadas de emergência nem suporte a múltiplas chamadas.

1. Na sua conta Telnyx autorizada, configure uma conexão de credenciais SIP e um perfil de voz de saída com os destinos permitidos e limites de gasto. Para receber, associe um número com capacidade de voz à conexão e configure o roteamento para a credencial. Configure a identificação de chamada de saída permitida na operadora (não fornecemos um número arbitrário).
2. No app, abra **Ligações reais**, insira usuário e senha SIP dedicados (não uma chave API), permita o microfone e toque Conectar. Aguarde o SDK confirmar o registro.
3. Digite um destino E.164 autorizado e confirme a chamada. A ligação usa internet e pode gerar cobrança. Teste o recebimento a partir de um telefone autorizado ligando ao número associado, com a tela aberta.
4. Teste atendimento, recusa, desligamento, áudio nos dois sentidos, silenciar e viva-voz. Deixe a tela aberta durante a chamada; ao sair a sessão é encerrada. Histórico apenas em memória.

Não armazena a senha SIP; não inclua senhas nem chaves no repositório. Para distribuir a usuários, use credencial por dispositivo e tokens temporários emitidos por backend autenticado. Não há garantia de gratuidade ou compatibilidade com serviços externos. Configure o limite de gastos na operadora antes de testar. Não foi validada uma ligação real sem uma conta e um número de voz configurados.

Referência oficial: https://developers.telnyx.com/docs/voice/webrtc/reference/android
