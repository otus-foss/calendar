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
  When the event no longer names the user, nothing is sent and the answer counts as refused. An answer
  from the list also counts as refused when the event no longer names the user on the listed date.

## Invitations that are only in a mail

A server puts an invitation into the calendar only when it knows the sender, as Stalwart does. One from
a stranger stays a mail. Calendar lists it all the same, on no day, until the user answers.

- It shows only in the Invitations list, in the count of its sidebar row, and on its own page. The days,
  the search, reminders, availability, and "Also at this time" read `StoredEvents.events`, which does
  not have it. It is in `StoredEvents.invitations`.
- It counts when the mail's file has a single event with the method `request`, the user is among its
  people and does not organize it, and it has not ended.
- The From address must be the organizer's address. Otherwise anyone could send an invitation in
  someone's name, so it stays in Mail.
- It is left out while its mail is in Junk or Trash, and once a calendar of the account has an event
  with its `uid`.
- Of several mails for one `uid` the newest counts, by `sequence` and then `updated`. A cancellation that
  is not older takes it away, also from Trash. Only the organizer who used the `uid` first can change it.
- An answer creates the event with that answer in the chosen calendar and tells the organizer, through
  the queue, so Undo and offline work. When the server has the event by then, as after an answer in
  Mail, the answer goes to that event. It shows as one event from the moment of the answer.
- That event has to be the one that was answered: the same date of the series or the series itself, the
  same organizer, and it still names the user. When the organizer has given it another time since, the
  answer is for the old one. In each of these cases the answer is refused and nothing is sent.
- When the answer arrived but its reply was lost, a later answer from another device stays.
- Before an answer goes out, the new mails are read. When the organizer has called the meeting off, the
  answer is refused and no event is made.
- An invitation that was in a calendar once is remembered, so deleting its event does not bring it back.
- A repeating one is answered as a whole, since no event can hold the answer to one date yet.
- Titles, names, and descriptions come from strangers and show as plain text, like every event's.

[Storage and sync](storage.md#invitations-in-mail) says what is read of the mails. Core's
`InvitationFile` compares a file with the stored event and makes the change that saves an answer, for
Mail's card too.

## Inviting

- "To" starts with the people already invited. Removing one and sending takes the invitation back.
- A typed address becomes a chip when it has a name, an `@`, and a domain with a dot.
- The addresses and the login of the event's account are the user's own. They are never suggested,
  and typing one leaves no chip. An address of the user's other account is like anyone's.
- A guest's calendar address counts as that guest, also where their email is another one. Other
  addresses of the user that are already guests stay on the event, though "To" does not show them.
- An event counts as the user's own time, for "You", "See times", and "Also at this time", when one of
  its calendars has it in `includeInAvailability`. Where the server does not say, the user's own
  calendars do and those shared with them do not.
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
- Sending saves the event through `EventRepository.save`. A series asks which events change. A server
  tells nobody about a single event that has ended, so no toast says invites were sent.
