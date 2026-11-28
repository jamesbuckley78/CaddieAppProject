import { useState } from 'react';
import { Linking, Pressable, StyleSheet, Text, View } from 'react-native';

import { reportIssue } from '@/api/issues';
import { Button } from '@/components/Button';
import { ErrorText } from '@/components/ErrorText';
import { ISSUE_LABEL } from '@/components/format';
import { Screen } from '@/components/Screen';
import { TextField } from '@/components/TextField';
import { colors } from '@/components/theme';
import type { IssueType } from '@/types';

const TYPES = Object.keys(ISSUE_LABEL) as IssueType[];

// Shown in red at the top of this screen. TODO: the club's real numbers.
const EMERGENCY_NUMBERS = [
  { label: 'Ambulance', number: '112' },
  { label: 'Ranger', number: '087 000 0001' },
  { label: 'Clubhouse', number: '087 000 0002' },
];

/** Tell the caddie master about a problem. It shows as a banner on their board. */
export default function ReportScreen() {
  const [type, setType] = useState<IssueType | null>(null);
  const [hole, setHole] = useState('');
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [sent, setSent] = useState(false);

  const holeNumber = hole ? Number(hole) : null;
  const holeOk = holeNumber === null || (Number.isInteger(holeNumber) && holeNumber >= 1 && holeNumber <= 18);

  async function send() {
    if (!type) return;
    setError(null);
    setBusy(true);
    try {
      await reportIssue(type, holeNumber, message);
      setSent(true);
      setType(null);
      setHole('');
      setMessage('');
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not send');
    } finally {
      setBusy(false);
    }
  }

  return (
    <Screen title="Report an issue">
      <View style={styles.emergency} accessibilityRole="alert">
        <Text style={styles.emergencyTitle}>Medical emergency? Call now - don't report it here.</Text>
        <View style={styles.emergencyRow}>
          {EMERGENCY_NUMBERS.map((c) => (
            // A `tel:` link opens the phone's dialler with the number filled in
            <Pressable key={c.number} onPress={() => Linking.openURL(`tel:${c.number.replace(/\s/g, '')}`)}
              accessibilityRole="link" accessibilityLabel={`Call ${c.label}, ${c.number}`}>
              <Text style={styles.emergencyLine}>
                {c.label}: <Text style={styles.emergencyNumber}>{c.number}</Text>
              </Text>
            </Pressable>
          ))}
        </View>
      </View>

      {sent && (
        <View style={[styles.card, styles.sentCard]}>
          <Text style={styles.big}>Sent</Text>
          <Text style={styles.muted}>The caddie master will see it on their board.</Text>
          <Button label="Report another" variant="secondary" onPress={() => setSent(false)} />
        </View>
      )}

      {!sent && (
        <View style={styles.card}>
          <Text style={styles.label}>What's wrong?</Text>
          {TYPES.map((t) => (
            <Pressable
              key={t}
              onPress={() => setType(t)}
              accessibilityRole="radio"
              accessibilityState={{ selected: type === t }}
              style={[styles.choice, type === t && styles.choiceSelected]}>
              <Text style={[styles.choiceText, type === t && styles.choiceTextSelected]}>{ISSUE_LABEL[t]}</Text>
            </Pressable>
          ))}
          <TextField label="Hole (optional)" value={hole} onChangeText={setHole} keyboardType="number-pad" placeholder="1-18" />
          {!holeOk && <Text style={styles.warn}>Hole must be a number from 1 to 18.</Text>}
          <TextField label="Details (optional - no names or medical details)" value={message} onChangeText={setMessage} placeholder="e.g. 4-ball on 7 very slow" />
          <ErrorText message={error} />
          <Button label="Send" onPress={send} loading={busy} disabled={!type || !holeOk} />
        </View>
      )}
    </Screen>
  );
}

const styles = StyleSheet.create({
  card: {
    backgroundColor: colors.card,
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: 10,
    padding: 16,
    gap: 10,
  },
  sentCard: { backgroundColor: colors.highlight },
  emergency: { backgroundColor: colors.danger, borderRadius: 10, padding: 12, gap: 4 },
  emergencyTitle: { color: '#ffffff', fontWeight: '700', fontSize: 15 },
  // Side by side, wrapping onto a second line on a narrow phone
  emergencyRow: { flexDirection: 'row', flexWrap: 'wrap', columnGap: 20 },
  emergencyLine: { color: '#ffffff', fontSize: 15, minHeight: 32, textAlignVertical: 'center' },
  emergencyNumber: { fontWeight: '700', textDecorationLine: 'underline' },
  big: { fontSize: 22, fontWeight: '700', color: colors.text },
  label: { fontSize: 14, fontWeight: '500', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  warn: { color: colors.danger, fontSize: 14 },
  choice: {
    minHeight: 44,
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: 8,
    paddingHorizontal: 12,
    justifyContent: 'center',
  },
  choiceSelected: { backgroundColor: colors.primary, borderColor: colors.primary },
  choiceText: { color: colors.text, fontWeight: '500' },
  choiceTextSelected: { color: colors.primaryText },
});
