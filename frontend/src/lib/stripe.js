// Stripe.js loader. One instance per publishable key, shared across every card surface so the
// script is only ever fetched once. The publishable key is public by design.
import { loadStripe } from '@stripe/stripe-js'

let promise = null
let forKey = null

export function stripeForKey(publishableKey) {
  if (!publishableKey) return null
  if (forKey !== publishableKey) {
    promise = loadStripe(publishableKey)
    forKey = publishableKey
  }
  return promise
}
