# SeatHold Qwen chat setup

The website's floating **Ask SeatHold** chat uses the authenticated API Gateway and `service-user`. With `DASHSCOPE_API_KEY` set, the service calls Alibaba Cloud Model Studio's Qwen API; without it, the assistant works in deterministic `RULES` mode using SeatHold's real event and account data. The browser never receives the provider key, and the assistant cannot perform booking or payment actions.

## Configure the provider key

Create an API key in Alibaba Cloud Model Studio. Set these environment variables on the machine/process that starts **service-user**, then restart that service:

```text
DASHSCOPE_API_KEY=<your Model Studio API key>
QWEN_MODEL=qwen-plus
QWEN_BASE_URL=https://dashscope.aliyuncs.com/compatible-mode/v1
```

In IntelliJ, open the `UserServiceApplication` run configuration and add them under **Environment variables**. For a terminal launch, export them in the shell before starting the service. Do not commit the real key or put it in Vue `.env` files.

If the key is for a different Model Studio region or workspace, set `QWEN_BASE_URL` to that region's OpenAI-compatible base URL; workspace-specific domains may require the workspace ID. See [Alibaba Cloud Model Studio's Chat Completions documentation](https://help.aliyun.com/en/model-studio/qwen-api-via-openai-chat-completions).

## Run and use

1. Start MySQL, Nacos, the services and the API Gateway as usual.
2. Start the web app with `cd seathold-web && npm run dev`.
3. Sign in. The chat launcher appears at the lower right for signed-in users.
4. Ask about upcoming events or how SeatHold works. The endpoint accepts at most eight recent messages and limits each message to 1,200 characters.

The endpoint is `POST /api/assistant/chat` through the Gateway and requires the existing JWT session. Without `DASHSCOPE_API_KEY`, it replies in `RULES` mode using live SeatHold data. When Qwen is configured, a provider/network error briefly opens a circuit breaker and the same request falls back to `RULES` mode.
