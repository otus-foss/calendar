# Invitations and inviting

`feature/invitations` holds the invitation list, one invitation, and "Invite people". The pages in
`app/pages` only hand it the repository contracts and the navigation.

## Answering

- The answer goes to the event's own calendar when the user may write to it, else the account's
  default, else its first writable one. The chip offers the account's other writable calendars.
- A swipe or a held row on the list answers with that same calendar. The toast's Undo takes it back.
  For a series it answers all of it, or one date when the organizer asked about that date alone.
- Everywhere else a repeating event first asks "Only this event" or "All events": on the invitation, in
  the event page's bar, and in the menu of a held event. `EventAnswering` asks and sends.
- "Only this event" also works while the series has no answer. The other dates then keep waiting. "All
  events" also replaces the answers given for single dates.
- "This and future events" is not offered, since it would split the organizer's series.
- Stalwart tells the organizer about one date only when the change names the answer on that date. So the
  app also sends an answer that equals the one of the series. The server does not store it.
- The event page shows `InvitationOfEvent` for someone else's event the user may answer. The bar
  marks the answer given; another answer, or another calendar, changes it.
- An answer finds the user by calendar address or email, also in an invitation to one date alone.
  When the event no longer names the user, nothing is sent and the answer counts as refused.

## Inviting

- "To" starts with the people already invited. Removing one and sending takes the invitation back.
- A typed address becomes a chip when it has a name, an `@`, and a domain with a dot.
- The addresses and the login of the event's account are the user's own. They are never suggested,
  and typing one leaves no chip. An address of the user's other account is like anyone's.
- Availability is asked once per person, for two weeks from the event. A server that has not
  answered after five seconds counts as not telling, so the person is "unknown".
- The server of a guest who was already invited counts the event itself, so the event's hour is taken
  out of what it says. For one who has not accepted, a `confirmed` period stays, since that is
  something else they agreed to. For one who accepted, the two cannot be told apart, and they count
  as free.
- "Next free time" tries quarter hours from 08:00 to 18:00, the closest to the event's time first,
  on its day and then the 14 days after. `freeTimes` holds these rules. The button shows only while
  someone is busy at the time shown.
- The Send button names the person, or counts the people with the first two of their pictures. On the
  times page its label says what sending does, such as "Move to 10:15 and send". Where that does not fit
  it reads "Send invites" over "Move to 10:15". "Save", for taking people off, names nobody.
- Sending saves the event through `EventRepository.save`. A series asks which events change.
