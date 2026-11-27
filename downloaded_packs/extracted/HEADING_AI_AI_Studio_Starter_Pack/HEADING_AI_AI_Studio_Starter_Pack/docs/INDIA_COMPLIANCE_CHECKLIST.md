# India Legal & Privacy Compliance Checklist — Engineering Input, Not Legal Advice

## Critical disclaimer
No software design, privacy policy, consent dialog, or checklist can guarantee that no fine or legal action will occur. Applicability depends on the actual product, data flows, users, distribution, business model, vendors, and laws in force. Obtain review from a qualified Indian privacy/technology lawyer before public release.

## DPDP Act readiness
Verify the Digital Personal Data Protection Act, 2023, commencement notifications, rules and official guidance current at launch. Do not assume every provision commenced on the same date.

Engineering checklist:
- Identify personal data and purposes for every feature.
- Identify the Data Fiduciary and any Data Processor/vendor roles.
- Give clear, accessible notice describing data categories, purposes, sharing and user rights.
- Obtain valid consent where required; make withdrawal as easy as giving consent.
- Provide grievance/contact mechanism and rights-request process as applicable.
- Minimize collection and retention; delete when purpose/legal basis no longer supports retention.
- Maintain reasonable security safeguards and breach response processes.
- Assess children's data requirements and age-related obligations; do not assume an adult-only flow.
- Maintain vendor/processor contracts and data-flow inventory.
- Avoid collecting sensitive screen/voice data by default.

## Other legal/policy checks
- IT Act, 2000 and applicable rules/amendments.
- CERT-In directions and incident/logging requirements where applicable.
- Consumer protection and truthful advertising claims.
- Copyright and open-source license compliance.
- Google Play Developer Program policies, including Accessibility API, user data, permissions, foreground services and Data safety disclosures.
- Any sector-specific obligations triggered by features or customers.

## Required launch artifacts
- Public privacy policy URL and in-app access.
- Data inventory and purpose register.
- Data-flow and vendor/subprocessor register.
- Consent and withdrawal UX evidence.
- Retention/deletion schedule.
- Security controls and incident response procedure.
- User grievance/contact route.
- Play Console Data safety and permission declarations consistent with actual behavior.
- Legal sign-off.

## Do not write
- “100% DPDP compliant” without qualified legal assessment.
- “No fine can ever be imposed.”
- “All data stays on device” if any cloud API, telemetry, backup or crash service receives data.
- “Offline” if the feature silently calls the network.
