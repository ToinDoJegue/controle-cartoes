# Controle de Cartões

App Android que organiza as compras do cartão e da conta:

- **Lê as notificações do banco** (Inter por padrão) sozinho, sem MacroDroid.
- **Lê a fatura em PDF, prints ou CSV**, inclusive pelo botão *Compartilhar* do app do banco.
- **Estabelecimento com o nome exato** da fatura/notificação.
- **Memória de estabelecimentos**: você categoriza uma vez e o app aprende.
- **Visão por fatura** (pelo dia de fechamento do cartão) ou por período livre.
- **Backup diário** num arquivo escolhido por você (ex.: Google Drive).
- **Avisa quando há versão nova** no GitHub e instala com um toque.
- **Relatórios com IA**: onde mais gastam, épocas de pico, padrões, gastos recorrentes, parcelas futuras e sugestões.
- **Modo Acompanhamento**: outro celular (ex.: da família) vê os dados e relatórios, sem poder alterar.
- **Cartões ocultos**: cartões marcados como ocultos não vão para quem acompanha.

## Modo Acompanhamento

1. No celular principal: Ajustes → Backup → escolha uma pasta do Google Drive. O arquivo é atualizado ~2 min depois de cada mudança.
2. Ajustes → Compartilhar com quem acompanha → crie `controle-cartoes-compartilhado.json` no Drive e compartilhe ESSE arquivo (Leitor). Não compartilhe o backup completo: ele contém os cartões ocultos.
3. No celular dela: instale o app, escolha "Só acompanhar" e selecione o arquivo (ou adicione um atalho dele em "Meu Drive" antes).
4. Alternativa manual: Ajustes → "Enviar os dados agora" pelo WhatsApp; no outro celular, abra o arquivo com o app.

Os dados ficam só no celular. A chave do Gemini fica criptografada no celular e nunca vai para o GitHub.

## Estrutura

| Pasta | O que tem |
|---|---|
| `dados/` | Banco de dados (SQLite), memória de estabelecimentos, cálculo da fatura |
| `ia/` | Chamadas ao Gemini e os textos (prompts) de leitura |
| `notif/` | Leitura e processamento das notificações |
| `importacao/` | Leitura de PDF/prints/CSV, conferência de duplicados, planilha antiga |
| `backup/`, `atualizacao/`, `tarefas/` | Backup, atualização automática e tarefas em segundo plano |
| `ui/` | Telas: Extrato, Revisar, Importar, Ajustes |

## Publicar no GitHub (uma vez só)

1. Crie um repositório **público** (ex.: `controle-cartoes`). Ele precisa ser público para o app conseguir baixar as atualizações sem senha. Nenhum dado seu vai para lá.
2. Em *Settings → Secrets and variables → Actions*, crie 4 secrets:
   - `KEYSTORE_BASE64`: o arquivo `release.jks` convertido em base64
   - `KEYSTORE_PASSWORD`, `KEY_ALIAS` e `KEY_PASSWORD`: os valores do arquivo `keystore.properties`
3. Envie o código e crie a primeira versão:
   ```
   git tag v1.0.0
   git push origin main --tags
   ```
4. O GitHub Actions gera o APK e publica em *Releases*. Instale esse APK no celular.

## Lançar uma atualização

Altere o código e crie uma tag nova (`v1.0.1`, `v1.1.0`...). O app avisa por notificação em até um dia, ou na hora se você tocar em *Ajustes → Verificar agora*.

## ⚠️ Guarde a chave de assinatura

`release.jks` e `keystore.properties` **não vão para o GitHub** (estão no `.gitignore`). Guarde uma cópia em lugar seguro. Se perder esses arquivos, as próximas versões não conseguem atualizar o app instalado: seria preciso desinstalar (e restaurar o backup).

## Primeiro uso no celular

1. **Ajustes → Inteligência artificial**: cole uma chave nova do Gemini.
2. **Ajustes → Leitura das notificações**: permita a leitura.
3. **Ajustes → Cartões**: informe os dias de fechamento e de vencimento.
4. **Ajustes → Backup**: escolha uma pasta do Google Drive.
5. **Importar → Trazer dados da planilha antiga**: baixe a aba *Transações* como CSV e escolha o arquivo.
