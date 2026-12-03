import cors from 'cors';
import express from 'express';

import {
  confirmDonationRecord,
  createDonationRecord,
  createDonationStore,
  getDonationRecord,
  isSandboxMode,
} from './donationsStore';

const app = express();
const store = createDonationStore();
const port = Number(process.env.PORT ?? 8787);

app.use(cors());
app.use(express.json());

app.get('/health', (_req, res) => {
  res.json({
    ok: true,
    sandbox: isSandboxMode(),
  });
});

app.post('/donations/create', (req, res) => {
  try {
    const idempotencyKey =
      (req.header('Idempotency-Key') ?? req.header('idempotency-key') ?? '') ||
      (typeof req.body?.idempotencyKey === 'string' ? req.body.idempotencyKey : '');

    const result = createDonationRecord(store, {
      amountInr: req.body?.amountInr,
      idempotencyKey,
    });

    res.status(result.created ? 201 : 200).json({
      donation: result.donation,
      sandbox: result.sandbox,
      checkoutUrl: result.donation.checkoutUrl,
    });
  } catch (error) {
    res.status(400).json({
      error: error instanceof Error ? error.message : 'Unable to create donation',
    });
  }
});

app.post('/donations/confirm', (req, res) => {
  try {
    const donationId = String(req.body?.donationId ?? '');
    if (!donationId) {
      res.status(400).json({ error: 'donationId is required' });
      return;
    }
    const donation = confirmDonationRecord(store, {
      donationId,
      succeed: req.body?.succeed,
    });
    res.json({ donation });
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Unable to confirm donation';
    const status = message === 'Donation not found' ? 404 : 400;
    res.status(status).json({ error: message });
  }
});

app.get('/donations/:id', (req, res) => {
  const donation = getDonationRecord(store, req.params.id);
  if (!donation) {
    res.status(404).json({ error: 'Donation not found' });
    return;
  }
  res.json({ donation });
});

const shouldListen =
  typeof require !== 'undefined' && require.main === module
    ? true
    : process.argv.some((arg) => arg.includes('server/index'));

if (shouldListen) {
  app.listen(port, '0.0.0.0', () => {
    console.log(`GeoSnap donation API listening on http://localhost:${port}`);
    console.log(`Sandbox mode: ${isSandboxMode() ? 'ON' : 'OFF'}`);
  });
}

export { app, store };
