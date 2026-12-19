# C3 developer advice

When a policy decision escalates a failure, `IncidentAdviser` can request an optional explanation for the developer. The result holds the original decision and any recommendation. A recommendation contains a possible cause, one next check, an exact quote from the evidence, and a statement of uncertainty.

The input adapter supplies sanitized evidence before an incident reaches C3. C3 sends at most 2,000 characters of that evidence to the configured provider, along with bounded job and failure context. It omits the repository, run ID, and the decision's internal reason. The adviser checks that the quoted text occurs in the exact excerpt it sent. That check ties the recommendation to the evidence. The developer still judges whether the proposed cause follows from it.

C3 requests advice for escalation decisions with evidence. A provider refusal, error, or unsupported quote leaves the original decision available. The recommendation fields contain text, and the provider receives no tools. The action executor continues to act on the existing policy decision.

## Verification

From the repository root, run the regular suite:

```powershell
.\mvnw.cmd -DargLine=-ea clean test
```

At the C3 milestone, the regular suite had 39 passing tests with assertions enabled and skipped the two opt-in model checks. The recorded C3 run enabled the installed Ollama model and passed 40 tests, with the hosted OpenAI check skipped. One offline test reads the assertion error from the [captured GitHub Actions demo](../../src/test/resources/github-actions/demo-failures/README.md), passes a structured event through the real B5 and B6 policy path, and verifies that the advice quotes that error and preserves the escalation. The test supplies the failure event itself. C1 will fetch the job log and classify it.

### Local model evidence

On December 13, 2026, ShipSafe ran against Ollama `0.40.22` and the installed `qwen2.5:1.5b` model at `127.0.0.1:11434`. The first saved run satisfied the format and quote checks but repeated an instruction as the possible cause. The prompt now includes a concrete example that distinguishes the required version from the observed version. A rerun with a synthetic failure produced:

```text
Decision: DEFAULT / escalate
Possible cause: The runner used Java 11, but the build requires Java 17.
Next check: Check the Java version selected by the workflow setup step.
Evidence: The runner reported Java 11.
Uncertainty: The log does not show which step selected the older version.
```

The test verifies the shape of the response, the quote, and the preserved decision. The example above was also checked by reading the advice against the source evidence. Retain developer review for model interpretations. The verified run used the downloaded local model and did not call OpenAI. The running server still had Ollama cloud features enabled. Restart it in local-only mode before using real repository excerpts.

## Run the demo with a local model

The project can run C3 without paid API access by using a downloaded Ollama model. [Install Ollama for Windows](https://docs.ollama.com/windows). To start its server with cloud features disabled, quit the system tray app if it is already running and run these commands in a PowerShell window. Keep that window open. [Ollama local-only mode](https://docs.ollama.com/faq#how-do-i-disable-ollamas-cloud-features)

```powershell
$env:OLLAMA_NO_CLOUD = '1'
ollama serve
```

In a second PowerShell window at the repository root, download the model once and opt in to the smoke test. The `qwen2.5:1.5b` download is about 986 MB. [Ollama model catalog](https://ollama.com/library/qwen2.5/tags)

```powershell
ollama pull qwen2.5:1.5b
$env:SHIPSAFE_OLLAMA_MODEL = 'qwen2.5:1.5b'
$env:SHIPSAFE_RUN_OLLAMA_ADVICE = 'true'
try {
    .\mvnw.cmd '-Dtest=OllamaAdviceProviderTest#requestsAdviceFromInstalledOllama' test
} finally {
    Remove-Item Env:SHIPSAFE_RUN_OLLAMA_ADVICE
}
```

The test sends a synthetic failure to the local process and prints a text recommendation beside the escalation. The local HTTP integration test runs automatically. A full model run requires an installed Ollama server and the downloaded model.

## Optional hosted provider check

The OpenAI check is available for projects with existing API access or credits. The local demo above is the route that requires no hosted billing.

`OpenAiAdviceProvider` uses the Responses API with [Structured Outputs](https://developers.openai.com/api/docs/guides/structured-outputs). With `OPENAI_API_KEY` already set in your environment, choose a compatible model that your API project can access and run:

```powershell
$env:SHIPSAFE_OPENAI_MODEL = '<your model ID>'
$env:SHIPSAFE_RUN_LIVE_ADVICE = 'true'
.\mvnw.cmd -Dtest=OpenAiAdviceSmokeTest test
Remove-Item Env:SHIPSAFE_RUN_LIVE_ADVICE
```

This opt-in check sends one synthetic Java-version failure to the configured model and prints the advice beside the escalation. The regular suite skips this check unless the environment flag is set.

To enter the key for the current PowerShell session, run the first line and paste the key at the hidden prompt. Then run the remaining lines. The final check prints a Boolean based on the key's format.

```powershell
$keyInput = Read-Host 'Paste your OpenAI API key' -AsSecureString
$env:OPENAI_API_KEY = ([pscredential]::new('OpenAI', $keyInput)).GetNetworkCredential().Password.Trim()
Remove-Variable keyInput
$env:OPENAI_API_KEY -cmatch '\A[!-~]+\z'
```

If the format check prints `False`, copy the key again and paste it at the prompt. The provider rejects malformed keys before constructing the HTTP header and keeps the key out of the setup error.

## Live GitHub checkpoint

C1 starts with the known demo run. Fetch one real failed job and its log, extract a sanitized excerpt, classify the failure, and show the policy decision in the terminal. A follow-up demo can use B7 to trace a skipped job and use C3 when the policy leaves diagnosis to a developer.
