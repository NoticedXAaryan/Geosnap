import { randomUUID } from 'crypto';

import type { DonationRecord, DonationStatus } from '../lib/types';
import { DONATION_AMOUNTS_INR } from '../lib/types';

export type DonationStore = {
  byId: Map<string, DonationRecord>;
  byIdempotencyKey: Map<string, string>;
};

export function createDonationStore(): DonationStore {
  return {
    byId: new Map(),
    byIdempotencyKey: new Map(),
  };
}

export type DonationEnv = Record<string, string | undefined>;

export function isSandboxMode(env: DonationEnv = process.env): boolean {
  const hasRazorpay = Boolean(env.RAZORPAY_KEY_ID && env.RAZORPAY_KEY_SECRET);
  const hasStripe = Boolean(env.STRIPE_SECRET_KEY);
  return !(hasRazorpay || hasStripe);
}

export function validateDonationAmount(amountInr: unknown): number {
  if (typeof amountInr !== 'number' || !Number.isFinite(amountInr) || !Number.isInteger(amountInr)) {
    throw new Error('amountInr must be an integer');
  }
  if (!(DONATION_AMOUNTS_INR as readonly number[]).includes(amountInr)) {
    throw new Error(`Unsupported amount. Allowed: ${DONATION_AMOUNTS_INR.join(', ')}`);
  }
  return amountInr;
}

export type CreateDonationInput = {
  amountInr: unknown;
  idempotencyKey: string | undefined | null;
};

export type CreateDonationOutput = {
  donation: DonationRecord;
  sandbox: boolean;
  created: boolean;
};

export function createDonationRecord(
  store: DonationStore,
  input: CreateDonationInput,
  env: DonationEnv = process.env,
): CreateDonationOutput {
  const amountInr = validateDonationAmount(input.amountInr);
  const idempotencyKey = input.idempotencyKey?.trim();
  if (!idempotencyKey) {
    throw new Error('Idempotency-Key header is required');
  }

  const existingId = store.byIdempotencyKey.get(idempotencyKey);
  if (existingId) {
    const existing = store.byId.get(existingId);
    if (!existing) {
      throw new Error('Idempotency mapping is corrupt');
    }
    return {
      donation: existing,
      sandbox: existing.provider === 'sandbox',
      created: false,
    };
  }

  const sandbox = isSandboxMode(env);
  const now = new Date().toISOString();
  const id = randomUUID();
  const donation: DonationRecord = {
    id,
    amountInr,
    currency: 'INR',
    status: 'created',
    idempotencyKey,
    provider: sandbox ? 'sandbox' : env.RAZORPAY_KEY_ID ? 'razorpay' : 'stripe',
    createdAt: now,
    updatedAt: now,
    checkoutUrl: sandbox
      ? `sandbox://donate/${id}`
      : undefined,
  };

  store.byId.set(id, donation);
  store.byIdempotencyKey.set(idempotencyKey, id);

  return { donation, sandbox, created: true };
}

export type ConfirmDonationInput = {
  donationId: string;
  succeed?: boolean;
};

export function confirmDonationRecord(
  store: DonationStore,
  input: ConfirmDonationInput,
): DonationRecord {
  const donation = store.byId.get(input.donationId);
  if (!donation) {
    throw new Error('Donation not found');
  }

  if (donation.status === 'succeeded' || donation.status === 'failed') {
    return donation;
  }

  const succeed = input.succeed !== false;
  const nextStatus: DonationStatus = succeed ? 'succeeded' : 'failed';
  const updated: DonationRecord = {
    ...donation,
    status: nextStatus,
    updatedAt: new Date().toISOString(),
    failureReason: succeed ? undefined : 'Payment was declined or cancelled',
  };
  store.byId.set(donation.id, updated);
  return updated;
}

export function getDonationRecord(store: DonationStore, id: string): DonationRecord | null {
  return store.byId.get(id) ?? null;
}
