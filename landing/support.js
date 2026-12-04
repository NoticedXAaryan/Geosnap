async function showCheckout() {
  const response = await fetch('./support.json');
  if (!response.ok) return;
  const { checkoutUrl } = await response.json();
  if (!checkoutUrl) return;

  const checkout = new URL(checkoutUrl);
  const hostedCheckoutDomains = ['github.com', 'buy.stripe.com', 'www.paypal.com', 'paypal.me', 'ko-fi.com', 'rzp.io', 'razorpay.me'];
  if (checkout.protocol !== 'https:' || !hostedCheckoutDomains.includes(checkout.hostname) ||
      checkout.username || checkout.password || checkout.port ||
      (checkout.hostname === 'github.com' && !checkout.pathname.startsWith('/sponsors/'))) return;

  const link = document.querySelector('#donate');
  link.href = checkout.href;
  link.hidden = false;
  document.querySelector('#donate-status').textContent = 'Your payment opens on the provider’s hosted checkout.';
}

showCheckout().catch(() => {
  // The contribution link works even when the checkout configuration is unavailable.
});
