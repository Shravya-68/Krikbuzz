export const sampleDeliveries = [
  { id: "18.2", ball: "18.2", mark: "1", text: "Nair opens the face and takes the easy single behind point.", kind: "run" },
  { id: "18.1", ball: "18.1", mark: "4", text: "Deeper cover! Mehra threads the gap and finds the rope.", kind: "boundary" },
  { id: "17.6", ball: "17.6", mark: "6", text: "Launched high over long-on. The chase is right back on track.", kind: "boundary" },
  { id: "17.5", ball: "17.5", mark: "2", text: "Good running into the deep; they come back for two.", kind: "run" },
  { id: "17.4", ball: "17.4", mark: "W", text: "Edge carries! The set batter departs after a brisk 38.", kind: "wicket" },
] as const;

export const sampleChat = [
  { id: "fan-1", name: "Mina Shah", time: "18.42", message: "That cover drive changed the whole mood in here.", flair: "LIVE TALK" },
  { id: "fan-2", name: "Jay Park", time: "18.40", message: "Twenty-five from sixteen. This is getting good.", flair: "FAN PICK" },
  { id: "fan-3", name: "Sam Okafor", time: "18.37", message: "Keep the strike moving and back the big over.", flair: "LIVE TALK" },
] as const;

export const sampleLeaderboard = [
  { rank: 1, name: "BoundaryTheory", points: 940, right: 18, initials: "BT" },
  { rank: 2, name: "MinaShah", points: 875, right: 16, initials: "MS" },
  { rank: 3, name: "CoverDriveJay", points: 820, right: 15, initials: "CJ" },
  { rank: 4, name: "you_on_the_rope", points: 760, right: 14, initials: "YR", self: true },
] as const;

export function matchAnswer(question: string): string {
  const query = question.toLowerCase();
  if (query.includes("win") || query.includes("chance")) {
    return "The demo model gives Mumbai Comets a 64% chance. They need 25 from 16, so one clean boundary over would move the balance quickly.";
  }
  if (query.includes("run") || query.includes("over")) {
    return "A score around 10–12 this over keeps the asking rate close to the current pace. This is a sample read, not a live forecast.";
  }
  if (query.includes("wicket") || query.includes("batter")) {
    return "Aarav Nair is the key at the crease in this sample match. If he stays through the next over, the finish looks much simpler.";
  }
  return "The chase is slightly ahead of the required pace. Keep the strike rotating, and watch the next over for the turning point. This answer is simulated.";
}