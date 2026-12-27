// Mirrors the back-end DTOs.
export const currencies = ['USD', 'EUR', 'GBP', 'SGD', 'VND'] as const;
export type Currency = typeof currencies[number];
export type Role = 'INVESTOR' | 'COMPLIANCE' | 'FUND_MANAGER';
export type FundStatus = 'DRAFT' | 'OPEN' | 'CLOSED';
export type InvestorType = 'INDIVIDUAL' | 'INSTITUTION';
export type KycStatus = 'DRAFT' | 'PENDING' | 'CHANGES_REQUESTED' | 'APPROVED' | 'REJECTED';
export type SubscriptionStatus =
  | 'SUBMITTED' | 'CHANGES_REQUESTED' | 'COMPLIANCE_APPROVED' | 'ACCEPTED' | 'REJECTED' | 'CANCELLED' | 'VOIDED';

export interface User { id: string; email: string; role: Role }

export interface Fund {
  currency: Currency;
  id: string;
  name: string;
  hardCap: number;
  minTicket: number;
  committedAmount: number;
  remaining: number;
  status: FundStatus;
  mine: boolean;
}

export interface FormField { key: string; label: string; kind: 'TEXT' | 'DATE' }
export interface ChecklistItem { code: string; label: string }
/** A document that KYC asks for. The last three are null until the investor uploads it. */
export interface KycDocument {
  type: string;
  label: string;
  fileName: string | null;
  size: number | null;
  uploadedAt: string | null;
}

export interface InvestorSummary {
  id: string;
  legalName: string | null; // only a draft may lack the name and the country
  country: string | null;
  investorType: InvestorType;
  kycStatus: KycStatus;
}

export interface Investor extends InvestorSummary {
  details: Record<string, string>;
  rejectReason: string | null;
  version: number;
  fields: FormField[];
  documents: KycDocument[];
  openComments: { field: string; message: string }[];
  checklist: ChecklistItem[];
  confirmedChecklist: string[];
}

export interface Subscription {
  currency: Currency;
  id: string;
  fundId: string;
  fundName: string;
  investorId: string;
  investorName: string;
  requestedAmount: number;
  acceptedAmount: number | null;
  status: SubscriptionStatus;
  reason: string | null;
  version: number;
  createdAt: string;
}

export interface Activity {
  id: number;
  action: string;
  note: string | null;
  actorEmail: string;
  actorRole: Role;
  createdAt: string;
}

export interface LedgerEntry {
  id: number;
  type: 'COMMITMENT' | 'REVERSAL';
  amount: number;
  committedAfter: number;
  subscriptionId: string;
  actorEmail: string;
  createdAt: string;
}

export interface Reconciliation { committedAmount: number; ledgerTotal: number; matches: boolean }

/** `outcome` is ACCEPTED or the code of the error that refused this one. */
export interface BatchResult { id: string; outcome: string; message: string }
