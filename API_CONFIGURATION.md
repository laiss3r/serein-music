# API configuration

The only implemented remote provider is Wikimedia Commons. It uses the public MediaWiki Action API and requires no API key. Search terms are sent to Commons; audio downloads and streams use HTTPS Wikimedia media URLs. Configure a genuine app/operator contact in the User-Agent in `di/Module.kt` and `downloads/DownloadWorker.kt` before deployment. Do not store credentials in the repository. Wikimedia API terms, rate limits, content licenses and individual file pages apply.

No integrations for Internet Archive, Jamendo, Free Music Archive or GitHub API are present. Adding them requires their own provider-specific authorization, licensing policy and error handling.
