# Pix Automático (Mercado Pago + Supabase + Firestore)

Esta função cria o QR Code Pix no **Mercado Pago**, recebe a confirmação automática (webhook) quando o cliente paga e libera os perfis/dias **direto no Firestore na hora**, sem você precisar gerar código.

## Passos para ativar (1 única vez)

1. **Pegar o Access Token do Mercado Pago:**
   - Acesse [Mercado Pago Developers](https://www.mercadopago.com.br/developers/panel/app) → sua aplicação → **Credenciais de produção** → copie o **Access Token** (`APP_USR-...`).

2. **Baixar a chave de serviço do Firebase:**
   - No Console do Firebase do projeto `gen-lang-client-0003693093` → **Configurações do projeto → Contas de serviço → Gerar nova chave privada** (baixa um arquivo `.json`).

3. **Subir a função no seu Supabase (`qdrpsdmdewlhueuzlqxo`):**
   ```bash
   supabase link --project-ref qdrpsdmdewlhueuzlqxo

   supabase secrets set \
     MERCADOPAGO_ACCESS_TOKEN="APP_USR-SEU_TOKEN_AQUI" \
     FIREBASE_DATABASE_ID="ai-studio-android-movflix-7823385b-3691-4ec3-9463-bd5a1df7eba5" \
     FIREBASE_SERVICE_ACCOUNT_JSON="$(cat sua-chave-firebase.json)"

   supabase functions deploy pix --no-verify-jwt
   ```
   *(O `--no-verify-jwt` é necessário apenas para o Mercado Pago conseguir entregar o webhook na URL pública; o próprio código valida o token Firebase do cliente nas chamadas do app e consulta a API oficial do Mercado Pago antes de liberar qualquer acesso.)*

4. **Ativar no app:**
   - A URL `https://qdrpsdmdewlhueuzlqxo.supabase.co/functions/v1/pix` já vem preenchida por padrão no app.
   - Abra o MovFlix como Admin → **Painel Admin → Códigos e Pix**
   - Ligue **Sistema de cobrança: LIGADO** e toque em **Salvar cobrança e Pix**.
