// Mirrors the back-end DTOs.
export type Role = 'INVESTOR' | 'COMPLIANCE' | 'FUND_MANAGER';
export type FundStatus = 'DRAFT' | 'OPEN' | 'CLOSED';
export type InvestorType = 'INDIVIDUAL' | 'INSTITUTION';
export type KycStatus = 'PENDING' | 'CHANGES_REQUESTED' | 'APPROVED' | 'REJECTED';
export type SubscriptionStatus =
  | 'SUBMITTED' | 'COMPLIANCE_APPROVED' | 'ACCEPTED' | 'REJECTED' | 'CANCELLED' | 'VOIDED';

export interface User { id: string; email: string; role: Role }

export interface Fund {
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

export interface InvestorSummary {
  id: string;
  legalName: string;
  country: string;
  investorType: InvestorType;
  kycStatus: KycStatus;
}

export interface Investor extends InvestorSummary {
  details: Record<string, string>;
  rejectReason: string | null;
  version: number;
  fields: FormField[];
  openComments: { field: string; message: string }[];
  checklist: ChecklistItem[];
  confirmedChecklist: string[];
}

export interface Subscription {
  id: string;
  fundId: string;
  fundName: string;
  investorId: string;
  investorName: string;
  requestedAmount: number;
  acceptedAmount: number | null;
  status: SubscriptionStatus;
  reason: string | null;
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
