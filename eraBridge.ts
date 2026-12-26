import { useEffect, useRef, useState } from "react";
import { registerPlugin, PluginListenerHandle } from "@capacitor/core";

export type Channel = "sms" | "whatsapp";
export type Contact = { name: string; number: string };
export type IncomingSms = { sender: string; number: string; body: string };
type Pending = { channel: Channel; text: string; matches: Contact[] };

interface EraPlugin {
  ensurePermissions(): Promise<{ accessibility: boolean }>;
  openAccessibilitySettings(): Promise<void>;
  searchContacts(o: { query: string }): Promise<{ contacts: Contact[] }>;
  openChat(o: { number: string; channel: Channel; text: string }): Promise<void>;
  speak(o: { text: string }): Promise<void>;
  addListener(e: "sendResult", cb: (r: { sent: boolean; channel: Channel }) => void): Promise<PluginListenerHandle>;
  addListener(e: "smsReceived", cb: (s: IncomingSms) => void): Promise<PluginListenerHandle>;
}

export const Era = registerPlugin<EraPlugin>("Era");

export function useEraMessaging() {
  const [pending, setPending] = useState<Pending | null>(null);
  const [status, setStatus] = useState("");
  const [inbox, setInbox] = useState<IncomingSms[]>([]);
  const busy = useRef(false);

  const announce = (text: string) => {
    setStatus(text);
    Era.speak({ text }).catch(() => {});
  };

  useEffect(() => {
    Era.ensurePermissions()
      .then(r => { if (!r.accessibility) setStatus("Accessibility Service on karein"); })
      .catch(e => setStatus(e.message));
    const a = Era.addListener("sendResult", r => {
      busy.current = false;
      setPending(null);
      const label = r.channel === "sms" ? "SMS" : "WhatsApp";
      announce(r.sent ? `${label} message send ho gaya hai`
                      : `${label} message send nahi hua, chat check karein`);
    });
    const b = Era.addListener("smsReceived", s => setInbox(list => [s, ...list].slice(0, 50)));
    return () => { a.then(h => h.remove()); b.then(h => h.remove()); };
  }, []);

  async function send(contact: Contact, channel: Channel, text: string) {
    if (busy.current) return;
    busy.current = !!text;
    setPending(null); // list foran band, loop khatam
    try {
      await Era.openChat({ number: contact.number, channel, text });
    } catch (e: any) {
      busy.current = false;
      announce(e.message);
    }
  }

  async function startMessage(name: string, channel: Channel, text = "") {
    try {
      await Era.ensurePermissions();
      const { contacts } = await Era.searchContacts({ query: name });
      if (!contacts.length) return announce(`${name} contact nahi mila`);
      const exact = contacts.length === 1 &&
        contacts[0].name.toLowerCase() === name.trim().toLowerCase();
      if (exact) return send(contacts[0], channel, text);
      setPending({ channel, text, matches: contacts });
    } catch (e: any) {
      announce(e.message);
    }
  }

  const selectContact = (c: Contact) => pending && send(c, pending.channel, pending.text);
  const cancel = () => setPending(null);

  return { pending, status, inbox, startMessage, selectContact, cancel,
           openAccessibilitySettings: () => Era.openAccessibilitySettings() };
}
