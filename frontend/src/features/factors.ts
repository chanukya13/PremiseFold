export type Guide = { short: string; question: string; low: string; mid: string; high: string }
export const guide: Record<string, Guide> = {
  problemSeverity: {
    short: 'Problem',
    question: 'How costly or disruptive is the problem for customers?',
    low: 'A minor inconvenience.',
    mid: 'A recurring frustration with a workaround.',
    high: 'A frequent, costly problem that customers actively try to solve.',
  },
  marketDemand: {
    short: 'Demand',
    question: 'How much demand have you observed in your target segment?',
    low: 'A guess about the size of the market.',
    mid: 'Several prospects describe the same need.',
    high: 'Customers actively seek a solution or sign up for a pilot.',
  },
  willingnessToPay: {
    short: 'Payment',
    question: 'What signs suggest the buyer would pay for this solution?',
    low: 'Pricing has not been discussed.',
    mid: 'Customers have discussed a budget or price.',
    high: 'Customers have paid, placed deposits or committed budget.',
  },
  competitiveDifferentiation: {
    short: 'Edge',
    question: 'Why would customers switch from their current alternative?',
    low: 'The offer is easy to substitute.',
    mid: 'Some buyers value a specific difference.',
    high: 'Buyers choose a demonstrated advantage over familiar alternatives.',
  },
  technicalFeasibility: {
    short: 'Feasibility',
    question: 'Can you deliver the core solution with available technology?',
    low: 'A critical dependency is unresolved.',
    mid: 'A prototype covers part of the workflow.',
    high: 'The essential workflow has been tested under realistic conditions.',
  },
  businessModelViability: {
    short: 'Model',
    question: 'Could revenue cover the cost to acquire and serve customers?',
    low: 'Costs and pricing are unknown.',
    mid: 'There is a plausible estimate for each customer.',
    high: 'Pilot revenue and costs support sustainable margins.',
  },
  customerAccessibility: {
    short: 'Reach',
    question: 'Can you reliably reach people who can make a buying decision?',
    low: 'The buyer is difficult to identify.',
    mid: 'You have some introductions or an untested channel.',
    high: 'A repeatable channel reaches qualified decision-makers.',
  },
  executionReadiness: {
    short: 'Readiness',
    question: 'How ready is your team to deliver and test a first version?',
    low: 'Critical skills or time are missing.',
    mid: 'The plan is defined with some gaps.',
    high: 'Skills, owners, time and resources are in place for a pilot.',
  },
}
