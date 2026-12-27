import type { KycStatus, Role, SubscriptionStatus } from './api/types';

/**
 * The text of the help page. It describes what the application really does, so a rule that changes
 * on the server must change here too. Each id is also the address of the question: /help#documents.
 */
export interface Question { id: string; question: string; answer: string[] }

/** Without `roles`, a topic is for everyone. */
export interface Topic { id: string; title: string; roles?: Role[]; questions: Question[] }

export const TOPICS: Topic[] = [
  {
    id: 'profile',
    title: 'Your investor profile',
    roles: ['INVESTOR'],
    questions: [
      {
        id: 'why-profile',
        question: 'Why do I need a profile?',
        answer: [
          'A fund must know who its investors are. This check is called KYC, for "know your customer".',
          'You fill in the profile once. After Compliance approves it, you can use it for every open fund.',
        ],
      },
      {
        id: 'documents',
        question: 'Which documents do I need?',
        answer: [
          'An individual uploads a government-issued photo ID and a proof of address.',
          'An institution uploads its certificate of incorporation and the photo ID of each beneficial owner. If there are several owners, put their IDs in one PDF.',
          'Each file must be a PDF, PNG or JPEG of at most 5 MB.',
        ],
      },
      {
        id: 'draft',
        question: 'Can I stop and finish my profile later?',
        answer: ['Yes. Choose Save draft and come back when you are ready. Compliance cannot see a new profile until you choose Send for review.'],
      },
      {
        id: 'fix-profile',
        question: 'Compliance asked for changes. What do I do?',
        answer: [
          'Open My profile. Each comment is next to the answer or document it is about.',
          'Fix those points and choose Send for review. Compliance then reviews the profile again.',
          'Compliance can already see the corrections that you save, but decides only after you send them.',
        ],
      },
      {
        id: 'edit-profile',
        question: 'Can I change my profile after sending it?',
        answer: ['Not while Compliance is reviewing it, and not after a final decision. You can change it only when Compliance asks for changes.'],
      },
      {
        id: 'profile-rejected',
        question: 'What happens if my profile is rejected?',
        answer: ['A rejection is final. The reason is shown on My profile and sent to you by email. You cannot edit the profile or subscribe to a fund with it.'],
      },
    ],
  },
  {
    id: 'subscribing',
    title: 'Subscribing to a fund',
    roles: ['INVESTOR'],
    questions: [
      {
        id: 'subscribe',
        question: 'How do I subscribe?',
        answer: [
          'Your profile must be approved first. Then open Funds, choose Subscribe next to an open fund, and enter an amount. It must be at least the minimum of that fund.',
          'Compliance checks your request, then the fund manager decides.',
        ],
      },
      {
        id: 'no-subscribe-button',
        question: 'Why is there no Subscribe button?',
        answer: ['Either your profile is not approved yet, or the fund is closed.'],
      },
      {
        id: 'payment',
        question: 'Do I pay when I send a request?',
        answer: ['No. A request is an offer to invest. FundFlow records the decision about it, but does not take or transfer money.'],
      },
      {
        id: 'reserved',
        question: 'Does my request reserve a place in the fund?',
        answer: ['No. Only an acceptance uses the room in a fund. A fund can receive more requests than it can accept, so it may be full before yours is decided.'],
      },
      {
        id: 'accepted-less',
        question: 'Why was a smaller amount accepted?',
        answer: ['The fund manager may accept all or part of your request, for example when the fund is almost full. The page of your subscription shows both amounts.'],
      },
      {
        id: 'change-amount',
        question: 'Can I change the amount or withdraw?',
        answer: [
          'You can withdraw a request until there is a final decision.',
          'You can change the amount when a reviewer asks for changes and the fund is still open. Otherwise, withdraw the request and, if the fund is open, send a new one.',
        ],
      },
      {
        id: 'sent-twice',
        question: 'The connection failed while I was sending. Will I subscribe twice?',
        answer: [
          'If the page is still open, send the same amount again. FundFlow recognises the retry and keeps only one request.',
          'If you reloaded the page, look under Subscriptions first to see whether the request arrived.',
        ],
      },
    ],
  },
  {
    id: 'kyc-review',
    title: 'Reviewing profiles',
    roles: ['COMPLIANCE'],
    questions: [
      {
        id: 'review-profile',
        question: 'How do I review a profile?',
        answer: [
          'Open KYC reviews and choose Review. Read the answers and open the documents.',
          'To approve, confirm every item of the checklist. The list depends on the investor type, and a high-risk country adds one more check.',
        ],
      },
      {
        id: 'changes-or-reject',
        question: 'Should I request changes or reject?',
        answer: [
          'Request changes when the investor can fix the problem. Choose Comment next to each answer or document, then Request changes.',
          'Reject only when the decision is final. The investor cannot edit a rejected profile or send it again.',
        ],
      },
      {
        id: 'review-offer',
        question: 'What do I check on a subscription?',
        answer: ['Whether this investor may offer this amount to this fund. Your approval does not use any room in the fund: it passes the request on to the fund manager.'],
      },
    ],
  },
  {
    id: 'fund-management',
    title: 'Managing a fund',
    roles: ['FUND_MANAGER'],
    questions: [
      {
        id: 'fund-life',
        question: 'What are the steps in the life of a fund?',
        answer: [
          'A new fund is a draft that only you can see. Open it to receive requests. Close it when you are done.',
          'The currency, hard cap and minimum cannot be changed after the fund is created. A closed fund cannot be opened again.',
        ],
      },
      {
        id: 'accept-several',
        question: 'Can I accept several requests at once?',
        answer: [
          'Yes. Open the fund, select up to 50 requests and choose Accept. Each is accepted for its full amount, oldest first.',
          'A request that no longer fits is not accepted, and the others continue. It stays waiting, so you can still open it and accept a part.',
        ],
      },
      {
        id: 'void',
        question: 'I accepted a request by mistake. Can I undo it?',
        answer: ['Yes, until the fund closes. Open the subscription and choose Void acceptance. The room in the fund becomes free again. The investor cannot use that request any more, but can send a new one.'],
      },
      {
        id: 'export',
        question: 'Can I export the subscriptions?',
        answer: ['Yes. Open your fund and choose Export CSV. The file lists every request with its status, currency, amounts, date and reason.'],
      },
    ],
  },
  {
    id: 'decisions',
    title: 'Making decisions',
    roles: ['COMPLIANCE', 'FUND_MANAGER'],
    questions: [
      {
        id: 'something-changed',
        question: 'Why does it say that something changed?',
        answer: ['Someone else acted on the same item while you had it open. Nothing you did was saved. The page now shows the latest version, so check it and decide again.'],
      },
      {
        id: 'reminder',
        question: 'The investor does not answer. What can I do?',
        answer: ['When changes were requested, choose Send reminder. The investor gets an email. Wait 24 hours before you send another. For a subscription, the fund must still be open.'],
      },
    ],
  },
  {
    id: 'capacity',
    title: 'Hard cap and ledger',
    questions: [
      {
        id: 'currency',
        question: 'Which currency does a fund use?',
        answer: [
          'The manager chooses one currency when creating the fund. All amounts for that fund use it. FundFlow does not convert money between currencies.',
          'You can use USD, EUR, GBP, SGD or VND. VND uses whole amounts. The others allow up to two decimal places.',
        ],
      },
      {
        id: 'hard-cap',
        question: 'What is the hard cap?',
        answer: [
          'The most money a fund accepts. The bar next to each fund shows how much is committed, and the vertical line is the hard cap.',
          'FundFlow refuses an acceptance that would go over it, even when several are made at the same moment.',
        ],
      },
      {
        id: 'ledger',
        question: 'What is the ledger?',
        answer: [
          'The list of every change to the committed amount of a fund. Compliance and the manager of the fund can read it.',
          'Entries are never changed or removed. When an acceptance is voided, a second entry reverses the first, so the history stays complete.',
        ],
      },
    ],
  },
  {
    id: 'account',
    title: 'Account and email',
    questions: [
      {
        id: 'forgot-password',
        question: 'I forgot my password',
        answer: [
          'On the login page, choose Forgot password. We send a 6-digit code that works for 10 minutes. Setting the new password logs you out everywhere else.',
          'No code? Check your spam folder and the spelling of your email. You can ask for another code after one minute. After 5 wrong codes, wait up to an hour.',
        ],
      },
      {
        id: 'google',
        question: 'Can I sign in with Google?',
        answer: [
          'When the login page shows Continue with Google, yes. The first time, it creates an investor account.',
          'If your email already has an account with a password, log in with that password instead.',
        ],
      },
      {
        id: 'logged-out',
        question: 'Why was I logged out?',
        answer: ['For your safety, you are logged out after 30 minutes without activity. Changing your password also logs out your other devices.'],
      },
      {
        id: 'emails',
        question: 'Which emails does FundFlow send?',
        answer: [
          'Investors get an email for each decision on their profile or subscriptions, and for a reminder. Everyone can receive a password code.',
          'Compliance and fund managers get no email about new work. They find it under KYC reviews and Subscriptions.',
        ],
      },
    ],
  },
];

/** What each status means, in the order in which they usually happen. */
export const SUBSCRIPTION_STATUSES: Record<SubscriptionStatus, string> = {
  SUBMITTED: 'Compliance checks the request.',
  CHANGES_REQUESTED: 'The investor must update the request and send it again, or withdraw it.',
  COMPLIANCE_APPROVED: 'The fund manager decides.',
  ACCEPTED: 'All or part of the amount is committed to the fund.',
  REJECTED: 'Refused by Compliance or the fund manager. This is final.',
  CANCELLED: 'The investor withdrew the request.',
  VOIDED: 'It was accepted by mistake, and the acceptance was undone.',
};

export const PROFILE_STATUSES: Record<KycStatus, string> = {
  DRAFT: 'Not sent yet. Only the investor can see it.',
  PENDING: 'Compliance is reviewing the profile.',
  CHANGES_REQUESTED: 'The investor must fix the points that Compliance commented on.',
  APPROVED: 'The investor can subscribe to every open fund.',
  REJECTED: 'Refused by Compliance. This is final.',
};
