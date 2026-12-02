# Local security and reporting

WattScope v0.1.0 is designed for a trusted operator on a single computer. The Compose deployment publishes the web service on loopback. PostgreSQL is accessible inside the Compose network. Keep local credentials and database volumes private. Other processes running on the same computer may access the API.

The service checks the Host header against configured authorities. Mutations require `X-WattScope-Request: 1`. Browser requests with an Origin must match an allowed origin. This protects browser interactions on the local site. Native local clients can send the header. Internet-facing access, shared tenants and user authentication require a separate deployment design.

For an unpublished checkout, contact the maintainer who supplied that copy privately. Once hosted on GitHub, use the repository's private **Report a vulnerability** action if its owner has enabled private advisories. When a private contact is unavailable, open a public issue requesting a private reporting channel, with only the affected version and contact request. Keep real meter records, credentials and confidential reproduction material out of public issues.
