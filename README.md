# PiriPhone

Diretório responsivo de números temporários compartilhados de vários países para testes autorizados de SMS. A página permite filtrar por nome ou DDI e abre o catálogo do serviço externo selecionado.

## Publicação

1. Em Settings → Pages, selecione Deploy from a branch.
2. Escolha a branch main, diretório /(root) e clique em Save.
3. GitHub Pages publicará index.html.

## Como funciona

- O catálogo principal abre o SMS Duo. A leitura pública é anunciada como gratuita e sem cadastro; copiar e atualizar pelo botão do provedor pode exigir conta gratuita.
- O diretório de países redireciona para as páginas de países do SMS24.me, como alternativa.
- O catálogo alternativo abre o site SMSPool.
- Os números e mensagens pertencem aos serviços externos. Não são gerados, atribuídos, armazenados ou fornecidos pelo PiriPhone.
- Não são necessárias credenciais para abrir o diretório.
- Não há garantia de disponibilidade ou compatibilidade com outros aplicativos.
- Números compartilhados não são privados. Utilize somente testes próprios e autorizados. Não use para contas pessoais, recuperação de senha ou mensagens confidenciais.

## Desenvolvimento

Abra index.html em seu navegador. Para o diretório estático não há dependências, backend, chaves secretas ou dados de demonstração.

## Integração privada Sinch

A pasta [sinch](sinch/README.md) usa o SDK oficial da Sinch para consultar números ativos com SMS e mensagens recebidas por um aplicativo autorizado. O painel Node.js é separado do GitHub Pages, executa somente em localhost e requer credenciais da conta Sinch. O número de teste deve ser ativado no provedor. Não há aluguel automático, geração fictícia ou exposição pública de SMS.

## Fontes

- https://www.smsduo.com/en/free-sms/
- https://sms24.me/en/countries
- https://www.smspool.net/free-sms-verification

## Telnyx (Vercel)

O painel privado em `sinch/public/index.html` consulta o estoque oficial da Telnyx usando o SDK `telnyx` e a variável `TELNYX_API_KEY` no servidor. Requer a chave privada já configurada do PiriPhone (`PIRIPHONE_ACCESS_TOKEN` ou `PIRIPHONE_ACESS_TOKEN`). A busca exibe recursos e tarifas quando retornados pela operadora. O administrador pode solicitar a ativação de um número individual após confirmar os preços exibidos. O servidor reconsulta disponibilidade e preço antes de enviar um pedido à Telnyx, sem repetição automática. Pedidos podem ficar pendentes e exigir documentação e configuração de SMS/voz; tarifas de uso e impostos podem ser adicionais. O saldo, a verificação da conta e a disponibilidade por país são determinados pela Telnyx. Não coloque credenciais no repositório.
