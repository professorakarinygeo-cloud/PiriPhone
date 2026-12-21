# PiriPhone + Sinch

Integração privada de leitura com o [SDK oficial da Sinch](https://github.com/sinch/sinch-sdk-node) e a Conversation API. Não inventa números, não aluga automaticamente, não envia SMS e não mostra mensagens ao público.

1. Abra https://dashboard.sinch.com/, crie um projeto autorizado e siga o assistente de SMS para ativar o número de teste elegível e associar o canal SMS a um aplicativo Conversation API. O número de teste tem validade de 14 dias, sujeito às regras e à disponibilidade da Sinch; não é acesso ilimitado gratuito.
2. No painel oficial, crie as chaves de acesso e anote o Project ID, o Key ID, o Key Secret, o App ID do aplicativo Conversation API e a região correspondente (us, eu ou br).
3. Neste diretório, com Node.js 20.11 ou posterior, execute npm install. Copie .env.example para .env e preencha os campos no arquivo local. Não envie segredos pelo chat, não faça commit de .env e não coloque credenciais no GitHub Pages.
4. Execute npm run check e npm start. Abra http://127.0.0.1:8787/ e clique Atualizar dados. O painel é exclusivamente local e consulta até 50 números ativos e até 50 mensagens recentes de texto recebidas pelo aplicativo selecionado. Configure o aplicativo em modo CONVERSATION e com armazenamento de mensagens habilitado, se permitido pela conta.

## Limites

- O site público no GitHub Pages continua estático. Este painel não é hospedado pelo Pages e não foi feito para expor na internet.
- O número do teste precisa ser ativado na Sinch. O painel não reserva ou compra números, não distribui números entre pessoas e não transforma o PiriPhone em operadora.
- Os SMS são provenientes do aplicativo Conversation API configurado, não de uma caixa filtrada por número individual. Use um aplicativo exclusivo para o número de teste, somente para testes próprios autorizados.
- As permissões, capacidades do número, validade e retenção dependem da conta Sinch. Nenhuma garantia de compatibilidade com serviços externos.
- Nunca reutilize o painel local como serviço público; uma implantação multiusuário exigiria autenticação, autorização, isolamento por usuário, HTTPS e revisão de privacidade e custos.

Documentação oficial: https://developers.sinch.com/docs/conversation/getting-started e https://developers.sinch.com/docs/sdks/node/sdk-reference-docs.

## Implantação privada na Vercel

Importe o repositório PiriPhone usando o diretório raiz `sinch` e o plano gratuito Hobby para testes pessoais. Configure o ambiente Production com SINCH_PROJECT_ID, SINCH_KEY_ID, SINCH_KEY_SECRET, SINCH_APP_ID, SINCH_REGION e PIRIPHONE_ACCESS_TOKEN. Use valores do painel Sinch e gere uma chave de acesso aleatória de no mínimo 24 caracteres (por exemplo, no gerenciador de senhas). Marque os segredos como Secret. Não os insira no código ou envie por chat. Faça um novo deploy depois de salvar as variáveis.

O site só consulta a Sinch após validar a chave privada informada no navegador; a chave não é salva no navegador pelo código e as respostas não são armazenadas. Sem a chave configurada, a API fica bloqueada. O painel permanece de leitura, sem atribuição automática, aluguéis ou envio de SMS. Para teste individual autorizado; não é um sistema multiusuário.
